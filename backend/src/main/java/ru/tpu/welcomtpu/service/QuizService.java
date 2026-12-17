package ru.tpu.welcomtpu.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import ru.tpu.welcomtpu.model.Quiz;
import ru.tpu.welcomtpu.repository.SchoolRepository;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Опросник "по очкам": payload содержит вопросы с вариантами ответов;
 * каждый вариант начисляет очки школам, результат — сортировка по сумме.
 *
 * Формат payload:
 * {
 *   "questions": [
 *     {
 *       "id": "q1",
 *       "text": "Что вам интереснее?",
 *       "options": [
 *         {"id": "o1", "text": "Робототехника", "scores": {"1": 3, "2": 1}}
 *       ]
 *     }
 *   ]
 * }
 * Ключи scores — id школ из таблицы schools, значения — очки (число).
 */
@Service
public class QuizService {

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON =
            new com.fasterxml.jackson.databind.ObjectMapper();

    private final SchoolRepository schoolRepository;
    private final tools.jackson.databind.ObjectMapper mapper;

    public QuizService(SchoolRepository schoolRepository, tools.jackson.databind.ObjectMapper mapper) {
        this.schoolRepository = schoolRepository;
        this.mapper = mapper;
    }

    /**
     * Приводит payload из запроса к строке JSON: объект сериализуется,
     * JSON-строка (двойное кодирование) разворачивается. Затем валидируется.
     */
    public String normalizePayload(Object rawPayload) {
        if (rawPayload == null) {
            throw badRequest("payload обязателен");
        }
        String json;
        try {
            json = mapper.writeValueAsString(rawPayload);
        } catch (Exception e) {
            throw badRequest("payload должен быть валидным JSON");
        }
        try {
            JsonNode n = JSON.readTree(json);
            if (n.isTextual()) { // payload пришёл строкой — разворачиваем
                json = n.textValue();
            }
        } catch (Exception ignored) {
            // не должен произойти: json только что сгенерирован маппером
        }
        return validatePayload(json);
    }

    /** Проверяет структуру payload, возвращает его как есть. 400 при ошибке. */
    public String validatePayload(String payload) {
        JsonNode root;
        try {
            root = JSON.readTree(payload);
        } catch (Exception e) {
            throw badRequest("payload должен быть валидным JSON");
        }
        if (root == null || !root.has("questions") || !root.get("questions").isArray()
                || root.get("questions").isEmpty()) {
            throw badRequest("payload.questions должен быть непустым массивом");
        }
        var seenQuestions = new java.util.HashSet<String>();
        var schoolIds = schoolRepository.findAll().stream()
                .map(s -> s.getId())
                .collect(java.util.stream.Collectors.toSet());

        for (JsonNode q : root.get("questions")) {
            requireText(q, "id", "payload.questions[].id");
            requireText(q, "text", "payload.questions[].text");
            String qId = q.get("id").asText();
            if (!seenQuestions.add(qId)) {
                throw badRequest("Дубликат question id '%s'".formatted(qId));
            }
            if (!q.has("options") || !q.get("options").isArray() || q.get("options").isEmpty()) {
                throw badRequest("Вопрос '%s': options должен быть непустым массивом".formatted(qId));
            }
            var seenOptions = new java.util.HashSet<String>();
            for (JsonNode o : q.get("options")) {
                requireText(o, "id", "payload.questions[].options[].id");
                requireText(o, "text", "payload.questions[].options[].text");
                String oId = o.get("id").asText();
                if (!seenOptions.add(oId)) {
                    throw badRequest("Дубликат option id '%s' в вопросе '%s'".formatted(oId, qId));
                }
                JsonNode scores = o.get("scores");
                if (scores == null || !scores.isObject()) {
                    throw badRequest("Вариант '%s': scores должен быть объектом {school_id: очки}".formatted(oId));
                }
                var fieldNames = scores.fieldNames();
                while (fieldNames.hasNext()) {
                    String key = fieldNames.next();
                    long schoolId;
                    try {
                        schoolId = Long.parseLong(key);
                    } catch (NumberFormatException e) {
                        throw badRequest("Вариант '%s': ключ scores '%s' не является id школы".formatted(oId, key));
                    }
                    if (!schoolIds.contains(schoolId)) {
                        throw badRequest("Вариант '%s': школа с id=%d не существует".formatted(oId, schoolId));
                    }
                    if (!scores.get(key).isNumber()) {
                        throw badRequest("Вариант '%s': очки для школы %s должны быть числом".formatted(oId, key));
                    }
                }
            }
        }
        return payload;
    }

    /**
     * Считает сумму очков по школам и возвращает рейтинг (по убыванию очков).
     * answers: пары (question_id, option_id); неизвестные пары игнорируются.
     */
    public List<RankedSchool> computeResult(Quiz quiz, List<Answer> answers) {
        JsonNode root;
        try {
            root = JSON.readTree(quiz.getPayload());
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Опросник повреждён: payload не читается");
        }
        var scoreBySchool = new HashMap<Long, Long>();
        if (answers != null) {
            for (Answer a : answers) {
                JsonNode option = findOption(root, a.questionId(), a.optionId());
                if (option == null) {
                    continue;
                }
                option.get("scores").fields().forEachRemaining(e -> {
                    long schoolId = Long.parseLong(e.getKey());
                    long points = e.getValue().asLong();
                    scoreBySchool.merge(schoolId, points, Long::sum);
                });
            }
        }
        if (scoreBySchool.isEmpty()) {
            return List.of();
        }
        var names = schoolRepository.findAllById(scoreBySchool.keySet()).stream()
                .collect(java.util.stream.Collectors.toMap(s -> s.getId(), s -> s.getName()));
        // школу могли удалить после создания опросника — не показываем её в результате
        return scoreBySchool.entrySet().stream()
                .filter(e -> names.containsKey(e.getKey()))
                .map(e -> new RankedSchool(e.getKey(), names.get(e.getKey()), e.getValue()))
                .sorted((a, b) -> Long.compare(b.score(), a.score()))
                .toList();
    }

    private static JsonNode findOption(JsonNode root, String questionId, String optionId) {
        if (questionId == null || optionId == null) {
            return null;
        }
        for (JsonNode q : root.get("questions")) {
            if (optionId != null && questionId.equals(q.path("id").asText())) {
                for (JsonNode o : q.get("options")) {
                    if (optionId.equals(o.path("id").asText())) {
                        return o;
                    }
                }
                return null;
            }
        }
        return null;
    }

    private static void requireText(JsonNode node, String field, String where) {
        if (node.get(field) == null || !node.get(field).isTextual()
                || node.get(field).asText().isBlank()) {
            throw badRequest("%s.%s обязателен".formatted(where, field));
        }
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    public record Answer(@com.fasterxml.jackson.annotation.JsonProperty("question_id") String questionId,
                         @com.fasterxml.jackson.annotation.JsonProperty("option_id") String optionId) {
    }

    public record RankedSchool(@com.fasterxml.jackson.annotation.JsonProperty("school_id") Long schoolId,
                               String name,
                               long score) {
    }
}
