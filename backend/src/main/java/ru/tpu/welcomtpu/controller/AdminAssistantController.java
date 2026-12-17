package ru.tpu.welcomtpu.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import ru.tpu.welcomtpu.service.AssistantService;

import java.util.Map;

/**
 * POST /api/v1/admin/assistant/reindex — полная переиндексация базы знаний
 * (после смены модели эмбеддингов или по желанию). Возвращает {cards, schools, errors}.
 */
@RestController
@RequestMapping("/api/v1/admin/assistant")
@RequiredArgsConstructor
public class AdminAssistantController {

    private final AssistantService assistant;

    @PostMapping("/reindex")
    public Map<String, Object> reindex() {
        if (!assistant.enabled()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Ассистент выключен (ai.enabled=false)");
        }
        long[] r = assistant.reindex();
        return Map.of("cards", r[0], "schools", r[1], "errors", r[2]);
    }
}
