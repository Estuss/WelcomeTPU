package ru.tpu.welcomtpu.controller;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonRawValue;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import ru.tpu.welcomtpu.model.Quiz;
import ru.tpu.welcomtpu.repository.QuizRepository;
import ru.tpu.welcomtpu.service.QuizService;

import java.net.URI;
import java.time.Instant;
import java.util.List;

/**
 * CRUD опросников для админов: /api/v1/admin/quizzes.
 */
@RestController
@RequestMapping("/api/v1/admin/quizzes")
@RequiredArgsConstructor
public class AdminQuizzesController {

    private final QuizRepository quizRepository;
    private final QuizService quizService;

    public record QuizDto(
            Long id,
            String title,
            @JsonRawValue String payload,
            @JsonProperty("created_at") Instant createdAt,
            @JsonProperty("updated_at") Instant updatedAt
    ) {
        public static QuizDto from(Quiz q) {
            return new QuizDto(q.getId(), q.getTitle(), q.getPayload(), q.getCreatedAt(), q.getUpdatedAt());
        }
    }

    public record UpsertRequest(@NotBlank String title, @NotBlank String payload) {
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<QuizDto> list() {
        return quizRepository.findAll().stream().map(QuizDto::from).toList();
    }

    @PostMapping
    @Transactional
    public ResponseEntity<QuizDto> create(@RequestBody UpsertRequest req) {
        String payload = quizService.validatePayload(req.payload());
        Quiz saved = quizRepository.save(Quiz.builder()
                .title(req.title().trim())
                .payload(payload)
                .build());
        return ResponseEntity.created(URI.create("/api/v1/admin/quizzes/" + saved.getId()))
                .body(QuizDto.from(saved));
    }

    @PutMapping("/{id}")
    @Transactional
    public QuizDto update(@PathVariable Long id, @RequestBody UpsertRequest req) {
        Quiz quiz = quizRepository.findById(id)
                .orElseThrow(() -> notFound(id));
        quiz.setTitle(req.title().trim());
        quiz.setPayload(quizService.validatePayload(req.payload()));
        return QuizDto.from(quizRepository.save(quiz));
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        if (!quizRepository.existsById(id)) {
            throw notFound(id);
        }
        quizRepository.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    private static ResponseStatusException notFound(Long id) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Опросник с id=%d не найден".formatted(id));
    }
}
