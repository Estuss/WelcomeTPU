package ru.tpu.welcomtpu.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import ru.tpu.welcomtpu.ai.AiProvider;
import ru.tpu.welcomtpu.config.AiProperties;
import ru.tpu.welcomtpu.repository.KnowledgeRepository;
import ru.tpu.welcomtpu.service.QuizService;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Фоновые AI-генерации для админки (карточки, кастомные карточки, опросники, теги).
 *
 * Схема без вебсокетов: POST /api/v1/admin/ai/generate ставит джобу и возвращает job_id,
 * фронт опрашивает GET /api/v1/admin/ai/generate/{id} раз в секунду.
 * Джобы живут в памяти с TTL (результат — черновик для админа, потеря при рестарте приемлема).
 *
 * kind:
 * - card_content  — title+content по брифу (PLAIN или MARKDOWN), заземлено на базу знаний;
 * - custom_doc    — payload кастомной карточки (TipTap doc-JSON, только текстовые блоки);
 * - card_polish   — переработка существующего текста по инструкции;
 * - suggest_tags  — теги по тексту карточки;
 * - quiz          — payload опросника, валидируется QuizService.validatePayload.
 */
@Service
@Slf4j
public class AiGenerationService {

    public static final List<String> KINDS = List.of("card_content", "custom_doc", "card_polish", "suggest_tags", "quiz");

    private static final int MAX_ITEM_CHARS = 1500;
    private static final int MAX_TAGS = 10;
    private static final Pattern JSON_FENCE = Pattern.compile("```(?:json)?\\s*(.+?)\\s*```", Pattern.DOTALL);

    /** Мутирующая джоба: статус и результат меняются фоновым потоком, читаются поллингом. */
    public static final class Job {
        public final String jobId;
        public final String kind;
        public final Instant createdAt;
        public volatile String status;
        public volatile Map<String, Object> result;
        public volatile String error;

        Job(String jobId, String kind, Instant createdAt) {
            this.jobId = jobId;
            this.kind = kind;
            this.createdAt = createdAt;
            this.status = "RUNNING";
        }
    }

    private final AiProperties props;
    private final AiProvider provider;
    private final KnowledgeRepository knowledge;
    private final QuizService quizService;
    private final ObjectMapper json = new ObjectMapper();

    @Value("${ai.generation.max-running:4}")
    private int maxRunning;
    @Value("${ai.generation.ttl-minutes:60}")
    private int ttlMinutes;

    private final Map<String, Job> jobs = new ConcurrentHashMap<>();
    private final ExecutorService executor = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "ai-generation");
        t.setDaemon(true);
        return t;
    });

    public AiGenerationService(AiProperties props, AiProvider provider,
                               KnowledgeRepository knowledge, QuizService quizService) {
        this.props = props;
        this.provider = provider;
        this.knowledge = knowledge;
        this.quizService = quizService;
    }

    // --- запуск и опрос -----------------------------------------------------------------

    /** Ставит джобу. 503 если фича выключена, 429 если слишком много параллельных джоб. */
    public Job start(String kind, Map<String, Object> input) {
        if (!props.enabled()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Ассистент сейчас недоступен");
        }
        if (!KINDS.contains(kind)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Неизвестный kind, допустимо: %s".formatted(KINDS));
        }
        purge();
        if (jobs.values().stream().filter(j -> "RUNNING".equals(j.status)).count() >= maxRunning) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Слишком много параллельных генераций, попробуйте позже");
        }
        Job job = new Job(UUID.randomUUID().toString(), kind, Instant.now());
        jobs.put(job.jobId, job);
        executor.execute(() -> run(job, input));
        return job;
    }

    /** Опрос статуса. 404 если джоба неизвестна или протухла. */
    public Job get(String jobId) {
        Job job = jobs.get(jobId);
        if (job == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Джоба не найдена");
        }
        if (job.createdAt.isBefore(Instant.now().minus(Duration.ofMinutes(ttlMinutes)))) {
            jobs.remove(jobId);
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Джоба не найдена");
        }
        return job;
    }

    /** Уборка протухших джоб (вызывается при постановке новой). */
    private void purge() {
        if (jobs.size() < 128) {
            return;
        }
        Instant cutoff = Instant.now().minus(Duration.ofMinutes(ttlMinutes));
        jobs.values().removeIf(j -> j.createdAt.isBefore(cutoff));
    }

    private void run(Job job, Map<String, Object> input) {
        try {
            job.result = switch (job.kind) {
                case "card_content" -> generateContent(input, false);
                case "card_polish" -> generateContent(input, true);
                case "custom_doc" -> generateCustomDoc(input);
                case "suggest_tags" -> suggestTags(input);
                case "quiz" -> generateQuiz(input);
                default -> throw new IllegalStateException(kindUnknown(job.kind));
            };
            job.status = "DONE";
        } catch (ResponseStatusException e) {
            job.status = "FAILED";
            job.error = e.getReason() == null ? "Ошибка валидации" : e.getReason();
        } catch (Exception e) {
            log.warn("AI generation {} failed: {}", job.kind, e.getMessage());
            job.status = "FAILED";
            job.error = "Не удалось сгенерировать: " + rootMessage(e);
        }
    }

    private static String kindUnknown(String kind) {
        return "Неизвестный kind: " + kind;
    }

    private static String rootMessage(Throwable e) {
        Throwable cur = e;
        while (cur.getCause() != null && cur.getCause() != cur) cur = cur.getCause();
        String m = cur.getMessage();
        return m == null ? cur.getClass().getSimpleName() : m;
    }

    // --- промпты ------------------------------------------------------------------------

    private static final String SYSTEM = """
            Ты — редактор портала «Welcome ТПУ» (справочник о ТПУ и его школах для абитуриентов и студентов).
            Пиши по-русски: живо, кратко и factual. Используй только факты из базы знаний и запроса,
            ничего не выдумывай. Ответ верни строго одним JSON-объектом без пояснений и без markdown-обёртки.
            """;

    /** Заземление на базу знаний: векторный поиск по брифу. */
    private String grounding(String query) {
        try {
            float[] qvec = provider.embed(List.of(query)).get(0);
            List<KnowledgeRepository.Hit> hits = knowledge.search(qvec, props.topK()).stream()
                    .filter(h -> h.score() >= props.minScore())
                    .toList();
            if (hits.isEmpty()) {
                return "База знаний по теме пуста — опирайся только на запрос.";
            }
            StringBuilder sb = new StringBuilder("Факты из базы знаний портала:\n\n");
            int total = 0;
            for (int i = 0; i < hits.size(); i++) {
                String item = "[F%d] %s\n%s\n\n".formatted(i + 1, hits.get(i).title(),
                        clip(hits.get(i).body(), MAX_ITEM_CHARS));
                if (total + item.length() > props.maxContextChars()) break;
                sb.append(item);
                total += item.length();
            }
            return sb.toString();
        } catch (Exception e) {
            log.warn("grounding failed: {}", e.getMessage());
            return "База знаний недоступна — опирайся только на запрос.";
        }
    }

    /** Чат-модель должна вернуть JSON-объект — достаём его из ответа (терпим ```-обёртки). */
    @SuppressWarnings("unchecked")
    private Map<String, Object> askJson(String userPrompt) {
        String answer = provider.chat(SYSTEM, userPrompt);
        String raw = answer.trim();
        Matcher fence = JSON_FENCE.matcher(raw);
        if (fence.find()) {
            raw = fence.group(1);
        } else {
            int from = raw.indexOf('{');
            int to = raw.lastIndexOf('}');
            if (from >= 0 && to > from) {
                raw = raw.substring(from, to + 1);
            }
        }
        return json.readValue(raw, Map.class);
    }

    private String schoolName(Long schoolId) {
        if (schoolId == null) return null;
        var row = knowledge.loadSchool(schoolId);
        return row == null ? null : row.name();
    }

    private static String clip(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }

    // --- kind: card_content / card_polish ----------------------------------------------

    private Map<String, Object> generateContent(Map<String, Object> input, boolean polish) {
        String format = str(input, "content_format", "PLAIN");
        if (!format.equals("PLAIN") && !format.equals("MARKDOWN")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "content_format: PLAIN или MARKDOWN");
        }
        String formatRule = "PLAIN".equals(format)
                ? "content — простой текст, абзацы разделяй \\n\\n, без markdown-разметки"
                : "content — в Markdown (заголовки ##, списки, **выделение**)";

        String task;
        if (polish) {
            String content = requireText(input, "content");
            String instruction = str(input, "instruction", "улучшить текст: грамотно, ясно и кратко");
            task = "Переработай текст карточки по инструкции. Инструкция: %s.\n\nТекущий заголовок: %s\n\nТекущий текст:\n%s\n\n%s."
                    .formatted(instruction,
                            str(input, "title", "(без заголовка)"),
                            clip(content, props.maxContextChars() / 2),
                            formatRule);
        } else {
            String brief = requireText(input, "brief");
            String school = schoolName(longOrNull(input, "school_id"));
            task = "Напиши карточку. Тема: %s.%s\n\n%s\n\nЗаголовок — до 100 символов, цепляющий. %s."
                    .formatted(brief,
                            school == null ? "" : "\nКарточка привязана к школе: " + school,
                            grounding(brief),
                            formatRule);
        }

        Map<String, Object> out = askJson(task);
        String title = clip(str(out, "title", "").trim(), 1024);
        String content = str(out, "content", "").trim();
        if (content.isBlank()) {
            throw new IllegalStateException("Пустой content в ответе модели");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("title", title.isBlank() ? null : title);
        result.put("content", content);
        result.put("content_format", format);
        return result;
    }

    // --- kind: custom_doc ---------------------------------------------------------------

    private static final String DOC_SCHEMA = """
            Схема документа (TipTap-подобный JSON, только эти типы узлов):
            {"type":"doc","content":[ ...блоки... ]}
            Блоки: {"type":"paragraph","content":[{"type":"text","text":"...","marks":[{"type":"bold"|"italic"|"underline"|"strike"|"link","attrs":{"href":"https://..."}}]}]}
            {"type":"heading","attrs":{"level":1|2|3},"content":[текстовые узлы]}
            {"type":"blockquote","content":[блоки]}
            {"type":"bulletList","content":[{"type":"listItem","content":[paragraph]}]}
            {"type":"orderedList","attrs":{"start":1},"content":[{"type":"listItem","content":[paragraph]}]}
            Запрещено: картинки, вложенные списки, пустые блоки. Каждый параграф и listItem обязан иметь content с текстом.
            """;

    private Map<String, Object> generateCustomDoc(Map<String, Object> input) {
        String brief = requireText(input, "brief");
        String school = schoolName(longOrNull(input, "school_id"));
        String task = """
                Составь содержимое карточки в свободной форме. Тема: %s.%s

                %s
                %s

                Ответ строго одним JSON-объектом: {"payload": <документ по схеме>}
                """.formatted(brief,
                school == null ? "" : "\nКарточка привязана к школе: " + school,
                grounding(brief),
                DOC_SCHEMA);
        Map<String, Object> out = askJson(task);
        Object payloadObj = out.get("payload");
        String payload = payloadObj == null ? "" : (payloadObj instanceof String s ? s : json.writeValueAsString(payloadObj));
        validateDoc(payload);
        return Map.of("payload", payload);
    }

    /** Серверная проверка doc-JSON — зеркало правил фронта (frontend/src/custom/model.js). */
    @SuppressWarnings("unchecked")
    private void validateDoc(String payload) {
        Map<String, Object> doc;
        try {
            doc = json.readValue(payload, Map.class);
        } catch (Exception e) {
            throw new IllegalStateException("payload не JSON");
        }
        if (!"doc".equals(doc.get("type"))) {
            throw new IllegalStateException("payload: корень должен быть doc");
        }
        validateBlocks(doc.get("content"), 0);
    }

    /** Разрешённые типы блоков и их дети (как во фронте). */
    private static final Map<String, String> BLOCK_CHILDREN = Map.of(
            "doc", "blocks", "blockquote", "blocks", "bulletList", "listItem",
            "orderedList", "listItem", "listItem", "blocks");

    @SuppressWarnings("unchecked")
    private void validateBlocks(Object content, int depth) {
        if (depth > 4 || !(content instanceof List<?> list) || list.isEmpty()) {
            throw new IllegalStateException("payload: пустой или слишком глубокий блок");
        }
        for (Object o : list) {
            if (!(o instanceof Map<?, ?> nodeMap)) {
                throw new IllegalStateException("payload: узел не объект");
            }
            Map<String, Object> node = (Map<String, Object>) nodeMap;
            String type = String.valueOf(node.get("type"));
            switch (type) {
                case "paragraph" -> validateInline(node.get("content"));
                case "heading" -> {
                    Object attrs = node.get("attrs");
                    int level = attrs instanceof Map<?, ?> a && a.get("level") instanceof Number n ? n.intValue() : -1;
                    if (level < 1 || level > 3) {
                        throw new IllegalStateException("payload: heading level 1..3");
                    }
                    validateInline(node.get("content"));
                }
                case "blockquote", "bulletList", "orderedList", "listItem" -> {
                    String childKind = BLOCK_CHILDREN.get(type);
                    Object inner = node.get("content");
                    if (!(inner instanceof List<?> innerList) || innerList.isEmpty()) {
                        throw new IllegalStateException("payload: пустой " + type);
                    }
                    for (Object child : innerList) {
                        String childType = String.valueOf(((Map<?, ?>) child).get("type"));
                        boolean ok = "blocks".equals(childKind)
                                ? childType.equals("paragraph") || childType.equals("heading")
                                || childType.equals("blockquote") || childType.equals("bulletList")
                                || childType.equals("orderedList") || childType.equals("listItem")
                                : childType.equals("listItem");
                        if (!ok) {
                            throw new IllegalStateException("payload: %s не может содержать %s".formatted(type, childType));
                        }
                        if (type.equals("listItem") && !childType.equals("paragraph")) {
                            throw new IllegalStateException("payload: listItem начинается с paragraph");
                        }
                        validateBlocks(((Map<String, Object>) child).get("content"), depth + 1);
                    }
                }
                case "image" -> throw new IllegalStateException("payload: картинки в генерации запрещены");
                default -> throw new IllegalStateException("payload: неизвестный тип узла " + type);
            }
        }
    }

    /** paragraph/heading содержат только text/hardBreak; text — непустой, marks известны. */
    @SuppressWarnings("unchecked")
    private void validateInline(Object content) {
        if (content == null) {
            return; // пустой paragraph допустим (как во фронте)
        }
        if (!(content instanceof List<?> list)) {
            throw new IllegalStateException("payload: content должен быть массивом");
        }
        for (Object o : list) {
            Map<String, Object> node = (Map<String, Object>) o;
            String type = String.valueOf(node.get("type"));
            if (type.equals("hardBreak")) {
                continue;
            }
            if (!type.equals("text")) {
                throw new IllegalStateException("payload: в параграфе только text");
            }
            String text = node.get("text") == null ? "" : node.get("text").toString();
            if (text.isEmpty()) {
                throw new IllegalStateException("payload: пустой text-узел");
            }
            Object marks = node.get("marks");
            if (marks instanceof List<?> markList) {
                for (Object m : markList) {
                    Map<String, Object> mark = (Map<String, Object>) m;
                    String mt = String.valueOf(mark.get("type"));
                    if (!List.of("bold", "italic", "underline", "strike", "link").contains(mt)) {
                        throw new IllegalStateException("payload: неизвестная метка " + mt);
                    }
                    if (mt.equals("link")) {
                        Object attrs = mark.get("attrs");
                        String href = attrs instanceof Map<?, ?> a && a.get("href") != null ? a.get("href").toString() : "";
                        if (!href.matches("(?i)^https?://.+")) {
                            throw new IllegalStateException("payload: link без корректного href");
                        }
                    }
                }
            }
        }
    }

    // --- kind: suggest_tags -------------------------------------------------------------

    private Map<String, Object> suggestTags(Map<String, Object> input) {
        String content = requireText(input, "content");
        String task = "Предложи до %d коротких тегов-хэштегов для карточки портала. Без решётки, одно-два слова.\n\nТекст:\n%s"
                .formatted(MAX_TAGS, clip(content, MAX_ITEM_CHARS * 2));
        Map<String, Object> out = askJson(task);
        Object tagsObj = out.get("tags");
        List<String> tags = new ArrayList<>();
        if (tagsObj instanceof List<?> list) {
            for (Object o : list) {
                if (o == null) continue;
                String tag = o.toString().trim().replaceAll("\\s+", " ").replaceFirst("^#", "");
                if (!tag.isBlank() && tag.length() <= 100 && !tags.contains(tag)) {
                    tags.add(tag);
                }
                if (tags.size() >= MAX_TAGS) break;
            }
        }
        return Map.of("tags", tags);
    }

    // --- kind: quiz ---------------------------------------------------------------------

    private Map<String, Object> generateQuiz(Map<String, Object> input) {
        String brief = requireText(input, "brief");
        List<KnowledgeRepository.SchoolRow> schools = knowledge.allSchools();
        String schoolList = schools.stream()
                .map(s -> "%d — %s".formatted(s.id(), s.name()))
                .reduce((a, b) -> a + "\n" + b).orElse("");
        String task = """
                Составь опросник «подбери школу ТПУ» из 5-6 вопросов. Тема/пожелания: %s

                Школы (id — название):
                %s

                Формат ответа строго такой (JSON):
                {"payload":{"questions":[{"id":"q1","text":"...","options":[{"id":"q1o1","text":"...","scores":{"1":2,"3":1}}]}]}}
                Правила: каждый вопрос 3-4 варианта ответа; каждый вариант содержит scores с очками
                1-3 для 1-3 релевантных школ (ключ — id школы); ids уникальны; варианты должны
                реально различать интересы (техника/естественные науки/гуманитарное/медицина и т.п.).
                %s
                """.formatted(brief, schoolList, grounding(brief));
        Map<String, Object> out = askJson(task);
        Object payloadObj = out.get("payload");
        String payload = payloadObj == null ? "" : (payloadObj instanceof String s ? s : json.writeValueAsString(payloadObj));
        // существующая валидация: структура + существование школ; 400 -> FAILED с текстом ошибки
        quizService.validatePayload(payload);
        return Map.of("payload", payload);
    }

    // --- утилиты ------------------------------------------------------------------------

    private static String requireText(Map<String, Object> input, String field) {
        String v = str(input, field, null);
        if (v == null || v.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Поле '%s' обязательно".formatted(field));
        }
        return v.trim();
    }

    private static String str(Map<String, Object> input, String field, String def) {
        Object v = input.get(field);
        return v == null ? def : v.toString();
    }

    private static Long longOrNull(Map<String, Object> input, String field) {
        Object v = input.get(field);
        if (v instanceof Number n) return n.longValue();
        if (v instanceof String s && !s.isBlank()) {
            try {
                return Long.parseLong(s.trim());
            } catch (NumberFormatException ignored) {
                // строка не id — игнорируем
            }
        }
        return null;
    }
}
