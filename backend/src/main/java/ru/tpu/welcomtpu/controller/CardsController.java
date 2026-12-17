package ru.tpu.welcomtpu.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import ru.tpu.welcomtpu.dto.CardDto;
import ru.tpu.welcomtpu.dto.CardMapper;
import ru.tpu.welcomtpu.model.CardType;
import ru.tpu.welcomtpu.model.Card;
import ru.tpu.welcomtpu.repository.CardRepository;

import java.util.Arrays;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/cards")
@RequiredArgsConstructor
public class CardsController {

    // открытие сессии на время маппинга ленивых связей (open-in-view выключен)

    private static final int DEFAULT_PAGE_SIZE = 50;
    private static final int MAX_PAGE_SIZE = 1000;

    private final CardRepository cardRepository;

    public record CardTypeDto(String code, String label) {}

    /** Актуальные типы карточек для клиентских списков выбора. */
    @GetMapping("/types")
    public List<CardTypeDto> types() {
        return Arrays.stream(CardType.values())
                .map(type -> new CardTypeDto(type.name(), type.getLabel()))
                .toList();
    }

    /**
     * GET /api/v1/cards — подборка карточек.
     *
     * @param schoolId не передан -> карточки "ТПУ в целом"; передан -> карточки школы
     * @param type     one of the values returned by GET /api/v1/cards/types
     * @param tag      фильтр по тегу (подборке), без учёта регистра
     * @param seed     seed для md5-перемешивания; не передан - генерируется для запроса
     *                 и возвращается в заголовке X-Seed
     */
    @GetMapping
    @Transactional(readOnly = true)
    public org.springframework.http.ResponseEntity<Page<CardDto>> list(
            @RequestParam(name = "school_id", required = false) Long schoolId,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String tag,
            @RequestParam(required = false) UUID seed,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size
    ) {
        CardType cardType = parseType(type);
        UUID effectiveSeed = seed != null ? seed : UUID.randomUUID();

        Pageable pageable = PageRequest.of(page, Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
        Page<CardDto> result = cardRepository
                .findPublished(schoolId, cardType != null ? cardType.name() : null,
                        tag != null && !tag.isBlank() ? tag.trim() : null,
                        effectiveSeed.toString(), pageable)
                .map(CardMapper::toDto);

        // если seed сгенерирован бэком - возвращаем его клиенту в заголовке,
        // чтобы он мог передать его при следующих страницах
        return org.springframework.http.ResponseEntity.ok()
                .header("X-Seed", effectiveSeed.toString())
                .body(result);
    }

    /**
     * GET /api/v1/cards/{id} — одна опубликованная (и уже наступившее время
     * publish_at) карточка, 404 иначе.
     */
    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    public CardDto get(@PathVariable UUID id) {
        Card card = cardRepository.findById(id)
                .filter(c -> c.getPublishedAt() != null)
                .filter(c -> c.getPublishAt() == null || !c.getPublishAt().isAfter(Instant.now()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Карточка с id=%s не найдена".formatted(id)));
        return CardMapper.toDto(card);
    }

    private static CardType parseType(String type) {
        if (type == null || type.isBlank()) {
            return null;
        }
        String upper = type.trim().toUpperCase(java.util.Locale.ROOT);
        try {
            return CardType.valueOf(upper);
        } catch (IllegalArgumentException ignored) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Недопустимый тип карточки '%s'. Разрешено: %s".formatted(type,
                            String.join(", ", Arrays.stream(CardType.values()).map(Enum::name).toList())));
        }
    }
}
