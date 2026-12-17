package ru.tpu.welcomtpu.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import ru.tpu.welcomtpu.ai.AiProvider;
import ru.tpu.welcomtpu.config.AiProperties;
import ru.tpu.welcomtpu.repository.KnowledgeRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * RAG-ассистент: векторный поиск по ai_knowledge (опубликованные карточки + описания школ),
 * собранный контекст уходит в чат-модель, ответ возвращается вместе со списком источников.
 *
 * Жизненный цикл индекса:
 * - публикация карточки / сохранение школы -> эмбеддинг сразу после коммита транзакции
 *   (сбой не валит сохранение: ночной джоб доиндексирует);
 * - черновик / удаление -> запись индекса удаляется;
 * - смена модели у провайдера -> POST /api/v1/admin/assistant/reindex.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class AssistantService {

    /** Лимит на один элемент контекста, чтобы один длинный story не съел весь промпт. */
    private static final int MAX_ITEM_CHARS = 2000;

    private static final String SYSTEM_PROMPT = """
            Ты — ассистент-экскурсовод портала «Welcome ТПУ» (справочник о ТПУ и его школах).
            Отвечай по-русски, кратко и по делу, только на основе фактов из базы знаний ниже.
            Если фактов недостаточно — так и скажи, что в базе нет информации по этому вопросу,
            и не выдумывай ничего. Ссылайся на источники вида [S1], [S2] только там, где это
            действительно уместно (конкретные цифры, даты, спорные утверждения); без нужды
            источники не перечисляй.
            """;

    private final AiProperties props;
    private final AiProvider provider;
    private final KnowledgeRepository knowledge;

    public boolean enabled() {
        return props.enabled();
    }

    // --- индексация -----------------------------------------------------------------

    /** Эмбеддинг карточки после коммита транзакции (не держим транзакцию на HTTP-вызове). */
    public void scheduleCardIndex(UUID cardId) {
        if (!props.enabled()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    var row = knowledge.loadCard(cardId);
                    if (row == null) {
                        knowledge.deleteCard(cardId);
                    } else {
                        indexCard(row);
                    }
                } catch (Exception e) {
                    log.warn("Не удалось проиндексировать карточку {}: {}", cardId, e.getMessage());
                }
            }
        });
    }

    /** Эмбеддинг школы после коммита транзакции. */
    public void scheduleSchoolIndex(long schoolId) {
        if (!props.enabled()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    var row = knowledge.loadSchool(schoolId);
                    if (row != null) {
                        indexSchool(row);
                    }
                } catch (Exception e) {
                    log.warn("Не удалось проиндексировать школу {}: {}", schoolId, e.getMessage());
                }
            }
        });
    }

    public void removeCard(UUID cardId) {
        knowledge.deleteCard(cardId);
    }

    public void removeSchool(long schoolId) {
        knowledge.deleteSchool(schoolId);
    }

    public void indexCard(KnowledgeRepository.CardRow card) {
        StringBuilder sb = new StringBuilder();
        if (card.schoolName() != null) {
            sb.append("Школа: ").append(card.schoolName()).append('\n');
        }
        sb.append(card.title()).append('\n')
                .append(truncate(card.content(), props.maxContextChars() / 2));
        String text = sb.toString();
        float[] vec = provider.embed(List.of(text)).get(0);
        knowledge.upsertCard(card.id(), card.schoolId(), card.title(), text, vec);
    }

    public void indexSchool(KnowledgeRepository.SchoolRow school) {
        String text = school.name() + "\n"
                + truncate(school.fullDescription() == null ? "" : school.fullDescription(),
                        props.maxContextChars() / 2);
        float[] vec = provider.embed(List.of(text)).get(0);
        knowledge.upsertSchool(school.id(), school.name(), text, vec);
    }

    /** Полная переиндексация (смена модели, ручной запуск). Возвращает [карточки, школы, ошибки]. */
    public long[] reindex() {
        long cards = 0, schools = 0, errors = 0;
        for (var c : knowledge.publishedCards()) {
            try {
                indexCard(c);
                cards++;
            } catch (Exception e) {
                errors++;
                log.warn("reindex: карточка {}: {}", c.id(), e.getMessage());
            }
        }
        for (var s : knowledge.allSchools()) {
            try {
                indexSchool(s);
                schools++;
            } catch (Exception e) {
                errors++;
                log.warn("reindex: школа {}: {}", s.id(), e.getMessage());
            }
        }
        return new long[]{cards, schools, errors};
    }

    /** Доиндексация пропущенного (эмбеддинг упал при сохранении); [доиндексировано, ошибок]. */
    public long[] backfill() {
        if (!props.enabled()) {
            return new long[]{0, 0};
        }
        long done = 0, errors = 0;
        for (var c : knowledge.pendingCards()) {
            try {
                indexCard(new KnowledgeRepository.CardRow(c.id(), c.schoolId(), null, c.title(), c.content()));
                done++;
            } catch (Exception e) {
                errors++;
                log.warn("backfill: карточка {}: {}", c.id(), e.getMessage());
            }
        }
        for (var s : knowledge.pendingSchools()) {
            try {
                indexSchool(new KnowledgeRepository.SchoolRow(s.id(), s.name(), s.fullDescription()));
                done++;
            } catch (Exception e) {
                errors++;
                log.warn("backfill: школа {}: {}", s.id(), e.getMessage());
            }
        }
        return new long[]{done, errors};
    }

    // --- вопрос-ответ ---------------------------------------------------------------

    public record Source(String type, String cardId, Long schoolId, String title, double score) {}

    public record Answer(String answer, List<Source> sources) {}

    /**
     * Ответ на вопрос: векторный поиск top-K, порог близости, контекст в чат-модель.
     * Если ничего релевантного — честный ответ «в базе нет» без вызова LLM.
     */
    public Answer ask(String question) {
        float[] qvec = provider.embed(List.of(question)).get(0);
        List<KnowledgeRepository.Hit> hits = knowledge.search(qvec, props.topK());

        List<KnowledgeRepository.Hit> relevant = hits.stream()
                .filter(h -> h.score() >= props.minScore())
                .toList();
        List<Source> sources = new ArrayList<>();
        if (relevant.isEmpty()) {
            return new Answer("В базе портала нет информации по этому вопросу. "
                    + "Попробуйте переформулировать вопрос.", sources);
        }

        StringBuilder context = new StringBuilder();
        int total = 0;
        for (int i = 0; i < relevant.size(); i++) {
            KnowledgeRepository.Hit h = relevant.get(i);
            String item = "[S%d] %s\n%s\n\n".formatted(i + 1, h.title(),
                    truncate(h.body(), Math.min(MAX_ITEM_CHARS, props.maxContextChars())));
            if (total + item.length() > props.maxContextChars()) {
                break;
            }
            context.append(item);
            total += item.length();
            sources.add(new Source(h.entityType(),
                    h.cardId() == null ? null : h.cardId().toString(),
                    h.schoolId(), h.title(), round(h.score())));
        }

        String userPrompt = "Вопрос пользователя: %s\n\nФакты из базы знаний:\n%s"
                .formatted(question, context);
        String answer = provider.chat(SYSTEM_PROMPT, userPrompt);
        return new Answer(answer, sources);
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }

    private static double round(double v) {
        return Math.round(v * 1000) / 1000.0;
    }
}
