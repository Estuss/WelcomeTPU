package ru.tpu.welcomtpu.controller;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import ru.tpu.welcomtpu.service.AssistantService;

import java.util.List;
import java.util.Map;

/**
 * Публичный RAG-ассистент. POST /api/v1/assistant/ask.
 * Работает только при ai.enabled=true, иначе 503.
 * Отдельный (строгий) rate limit — см. RateLimitFilter.
 */
@RestController
@RequestMapping("/api/v1/assistant")
@RequiredArgsConstructor
public class AssistantController {

    private final AssistantService assistant;

    public record AskRequest(@NotBlank @Size(max = 1000) String question) {}

    public record SourceDto(
            String type,
            @JsonProperty("card_id") String cardId,
            @JsonProperty("school_id") Long schoolId,
            String title,
            double score) {}

    @PostMapping("/ask")
    public Map<String, Object> ask(@jakarta.validation.Valid @RequestBody AskRequest req) {
        if (!assistant.enabled()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Ассистент сейчас недоступен");
        }
        AssistantService.Answer answer = assistant.ask(req.question().trim());
        List<SourceDto> sources = answer.sources().stream()
                .map(s -> new SourceDto(s.type(), s.cardId(), s.schoolId(), s.title(), s.score()))
                .toList();
        return Map.of(
                "answer", answer.answer(),
                "sources", sources);
    }
}
