package ru.tpu.welcomtpu.controller;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonRawValue;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import ru.tpu.welcomtpu.model.Quiz;
import ru.tpu.welcomtpu.repository.QuizRepository;
import ru.tpu.welcomtpu.service.QuizService;

import java.util.List;

/**
 * Публичные эндпоинты опросника:
 * GET /api/v1/quizzes — список; GET /api/v1/quizzes/{id} — вопросы;
 * POST /api/v1/quizzes/{id}/submit — результат (рейтинг школ по очкам).
 */
@RestController
@RequestMapping("/api/v1/quizzes")
@RequiredArgsConstructor
public class QuizzesController {

    private final QuizRepository quizRepository;
    private final QuizService quizService;

    public record QuizListItemDto(Long id, String title) {
    }

    public record QuizDto(Long id, String title, @JsonRawValue String payload) {
        public static QuizDto from(Quiz q) {
            return new QuizDto(q.getId(), q.getTitle(), q.getPayload());
        }
    }

    public record SubmitRequest(List<QuizService.Answer> answers) {
    }

    public record SubmitResultDto(List<QuizService.RankedSchool> results) {
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<QuizListItemDto> list() {
        return quizRepository.findAll().stream()
                .map(q -> new QuizListItemDto(q.getId(), q.getTitle()))
                .toList();
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    public QuizDto get(@PathVariable Long id) {
        return quizRepository.findById(id)
                .map(QuizDto::from)
                .orElseThrow(() -> notFound(id));
    }

    @PostMapping("/{id}/submit")
    @Transactional(readOnly = true)
    public SubmitResultDto submit(@PathVariable Long id, @RequestBody SubmitRequest req) {
        Quiz quiz = quizRepository.findById(id)
                .orElseThrow(() -> notFound(id));
        return new SubmitResultDto(quizService.computeResult(quiz, req.answers()));
    }

    private static ResponseStatusException notFound(Long id) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Опросник с id=%d не найден".formatted(id));
    }
}
