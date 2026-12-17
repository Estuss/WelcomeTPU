package ru.tpu.welcomtpu.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.tpu.welcomtpu.service.AiGenerationService;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * AI-генерации для админки. POST /api/v1/admin/ai/generate ставит фоновую джобу (202 + job_id),
 * GET /api/v1/admin/ai/generate/{jobId} — статус/результат (фронт опрашивает раз в секунду).
 * Виды: card_content, custom_doc, card_polish, suggest_tags, quiz (см. AiGenerationService).
 */
@RestController
@RequestMapping("/api/v1/admin/ai")
@RequiredArgsConstructor
public class AdminAiController {

    private final AiGenerationService generations;

    /** Поставить джобу генерации. 202 Accepted + job_id. */
    @PostMapping("/generate")
    public ResponseEntity<Map<String, Object>> generate(@RequestBody Map<String, Object> input) {
        String kind = input.get("kind") == null ? "" : input.get("kind").toString();
        AiGenerationService.Job job = generations.start(kind, input);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("job_id", job.jobId);
        body.put("kind", job.kind);
        body.put("status", job.status);
        return ResponseEntity.accepted().body(body);
    }

    /** Статус джобы: RUNNING / DONE (с result) / FAILED (с error). 404 — неизвестна или протухла. */
    @GetMapping("/generate/{jobId}")
    public Map<String, Object> status(@PathVariable String jobId) {
        AiGenerationService.Job job = generations.get(jobId);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("job_id", job.jobId);
        body.put("kind", job.kind);
        body.put("status", job.status);
        body.put("created_at", job.createdAt.toString());
        body.put("result", job.result);
        body.put("error", job.error);
        return body;
    }
}
