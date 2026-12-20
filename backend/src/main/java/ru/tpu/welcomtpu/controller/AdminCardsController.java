package ru.tpu.welcomtpu.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import ru.tpu.welcomtpu.auth.AdminAuthFilter;
import ru.tpu.welcomtpu.auth.JwtService.AuthUser;
import ru.tpu.welcomtpu.dto.AdminCardDto;
import ru.tpu.welcomtpu.dto.CardRevisionDto;
import ru.tpu.welcomtpu.dto.CardUpsertRequest;
import ru.tpu.welcomtpu.model.*;
import ru.tpu.welcomtpu.repository.*;
import ru.tpu.welcomtpu.service.AssistantService;
import ru.tpu.welcomtpu.service.CustomDocValidator;
import ru.tpu.welcomtpu.service.CardRevisionService;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
/**
 * CRUD карточек для админов: POST / PUT / DELETE /api/v1/admin/cards.
 * Поддерживает все типы, включая новый QR.
 */
@RestController
@RequiredArgsConstructor
public class AdminCardsController {
    private static final String ADMIN_CARDS_PATH = "/api/v1/admin/cards";

    private final CardRepository cardRepository;
    private final SchoolRepository schoolRepository;
    private final AssetRepository assetRepository;
    private final TagRepository tagRepository;
    private final CardRevisionService revisionService;
    private final CardRevisionRepository revisionRepository;
    private final AssistantService assistant;

    @PostMapping(AdminAuthFilter.CODEX_DRAFTS_PATH)
    @Transactional
    public ResponseEntity<AdminCardDto> createCodexDraft(@Valid @RequestBody CardUpsertRequest req,
                                                         @RequestAttribute("auth.user") AuthUser creator) {
        if (req.publishedAt() != null || req.publishAt() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Интеграция Codex может создавать только черновики");
        }
        return create(req, creator);
    }

    /**
     * POST /api/v1/admin/cards — создать карточку.
     * 201 Created, 400 — валидация, 409 — дубликат unique_hash.
     */
    @PostMapping(ADMIN_CARDS_PATH)
    @Transactional
    public ResponseEntity<AdminCardDto> create(@Valid @RequestBody CardUpsertRequest req,
                                               @RequestAttribute("auth.user") AuthUser creator) {
        String uniqueHash = computeHash(req);
        if (cardRepository.existsByUniqueHash(uniqueHash)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Карточка с таким содержимым уже существует");
        }

        Card card = apply(new Card(), req);
        card.setCreatedByUserId(creator.userId());
        card.setCreatedByUsername(creator.username());
        card.setUpdatedByUserId(creator.userId());
        card.setUpdatedByUsername(creator.username());
        card.setUniqueHash(uniqueHash);
        card = cardRepository.save(card);
        revisionService.record(card, CardRevisionService.CREATE, creator);
        if (card.getPublishedAt() != null) {
            assistant.scheduleCardIndex(card.getId());
        }
        return ResponseEntity.created(URI.create("/api/v1/admin/cards/" + card.getId()))
                .body(AdminCardDto.from(card));
    }

    /**
     * PUT /api/v1/admin/cards/{id} — полное обновление. 200 OK, 404 если нет.
     */
    @PutMapping(ADMIN_CARDS_PATH + "/{id}")
    @Transactional
    public AdminCardDto update(@PathVariable UUID id, @Valid @RequestBody CardUpsertRequest req,
                               @RequestAttribute("auth.user") AuthUser actor) {
        Card card = cardRepository.findById(id)
                .orElseThrow(() -> notFound(id));

        String uniqueHash = computeHash(req);
        cardRepository.findByUniqueHash(uniqueHash)
                .filter(other -> !other.getId().equals(id))
                .ifPresent(other -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Карточка с таким содержимым уже существует (id=%s)".formatted(other.getId()));
                });

        // переход статуса публикации определяет action для истории
        boolean wasPublished = card.getPublishedAt() != null;
        apply(card, req);
        card.setUniqueHash(uniqueHash);
        card.setUpdatedByUserId(actor.userId());
        card.setUpdatedByUsername(actor.username());
        card = cardRepository.save(card);
        String action = !wasPublished && card.getPublishedAt() != null ? CardRevisionService.PUBLISH
                : wasPublished && card.getPublishedAt() == null ? CardRevisionService.UNPUBLISH
                : CardRevisionService.UPDATE;
        revisionService.record(card, action, actor);
        if (card.getPublishedAt() != null) {
            assistant.scheduleCardIndex(card.getId());
        } else {
            assistant.removeCard(card.getId());
        }
        return AdminCardDto.from(card);
    }

    /**
     * DELETE /api/v1/admin/cards/{id} — удалить карточку (детали удаляются каскадом). 204.
     */
    @DeleteMapping(ADMIN_CARDS_PATH + "/{id}")
    @Transactional
    public ResponseEntity<Void> delete(@PathVariable UUID id,
                                       @RequestAttribute("auth.user") AuthUser actor) {
        Card card = cardRepository.findById(id)
                .orElseThrow(() -> notFound(id));
        revisionService.record(card, CardRevisionService.DELETE, actor);
        cardRepository.delete(card);
        assistant.removeCard(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * GET /api/v1/admin/cards/{id}/history — история изменений карточки,
     * новые сверху. Снимок (snapshot) — полное состояние карточки после действия.
     */
    @GetMapping(ADMIN_CARDS_PATH + "/{id}/history")
    @Transactional(readOnly = true)
    public List<CardRevisionDto> history(@PathVariable UUID id) {
        if (!cardRepository.existsById(id)) {
            throw notFound(id);
        }
        return revisionRepository.findByCardIdOrderByCreatedAtDescIdDesc(id).stream()
                .map(CardRevisionDto::from)
                .toList();
    }

    // ---------------------------------------------------------------------

    private Card apply(Card card, CardUpsertRequest req) {
        CardType type = req.parsedType();
        card.setType(type);
        card.setSchool(req.schoolId() != null
                ? schoolRepository.findById(req.schoolId())
                        .orElseThrow(() -> badRequest("Школа с id=%d не найдена".formatted(req.schoolId())))
                : null);
        card.setTitle(req.title().trim());
        card.setContent(req.content());
        card.setContentFormat(req.parsedContentFormat());
        card.setPublishedAt(req.publishedAt());
        card.setPublishAt(req.publishAt());

        // детали: обновляем существующие in-place (к cascading replace @MapsId-сущностей
        // Hibernate некорректно применяет orphanRemoval), создаём только при отсутствии
        switch (type) {
            case EVENT -> {
                var d = req.eventDetails();
                if (d == null) {
                    throw badRequest("Для типа EVENT обязательно поле event_details");
                }
                EventDetail e = card.getEventDetails();
                if (e == null) {
                    e = new EventDetail();
                    e.setCard(card);
                    card.setEventDetails(e);
                }
                e.setStartDate(d.startDate());
                e.setEndDate(d.endDate());
                e.setStartTime(d.startTime());
                e.setEndTime(d.endTime());
                e.setLocation(d.location());
                e.setDetailsUrl(d.detailsUrl());
            }
            case STATISTIC -> {
                var d = req.statisticDetails();
                if (d == null) {
                    throw badRequest("Для типа STATISTIC обязательно поле statistic_details");
                }
                StatisticDetail s = card.getStatisticDetails();
                if (s == null) {
                    s = new StatisticDetail();
                    s.setCard(card);
                    card.setStatisticDetails(s);
                }
                s.setValue(d.value());
                s.setUnit(d.unit());
                s.setPeriod(d.period());
                s.setSource(d.source());
            }
            case PERSON -> {
                var d = req.personDetails();
                if (d == null) {
                    throw badRequest("Для типа PERSON обязательно поле person_details");
                }
                PersonDetail p = card.getPersonDetails();
                if (p == null) {
                    p = new PersonDetail();
                    p.setCard(card);
                    card.setPersonDetails(p);
                }
                p.setFullName(d.fullName());
                p.setPhoto(d.photoAssetId() != null ? requireAsset(d.photoAssetId()) : null);
                p.setBio(d.bio());
                p.setAchievements(d.achievements());
            }
            case MEDIA -> {
                var d = req.mediaDetails();
                if (d == null) {
                    throw badRequest("Для типа MEDIA обязательно поле media_details");
                }
                MediaDetail.MediaType mediaType;
                try {
                    mediaType = MediaDetail.MediaType.valueOf(d.mediaType().trim().toUpperCase());
                } catch (IllegalArgumentException e) {
                    throw badRequest("Недопустимый media_type '%s'. Разрешено: PHOTO, VIDEO".formatted(d.mediaType()));
                }
                MediaDetail m = card.getMediaDetails();
                if (m == null) {
                    m = new MediaDetail();
                    m.setCard(card);
                    card.setMediaDetails(m);
                }
                m.setMediaType(mediaType);
                m.setAsset(d.assetId() != null ? requireAsset(d.assetId()) : null);
                m.setExternalUrl(d.externalUrl());
                m.setCaption(d.caption());
                m.setDescription(d.description());
                m.setSource(d.source());
            }
            case QR -> {
                var d = req.qrDetails();
                if (d == null) {
                    throw badRequest("Для типа QR обязательно поле qr_details");
                }
                QrDetail q = card.getQrDetails();
                if (q == null) {
                    q = new QrDetail();
                    q.setCard(card);
                    card.setQrDetails(q);
                }
                q.setTargetUrl(requireValidHttpUrl(d.targetUrl(), "qr_details.target_url"));
                q.setCaption(d.caption());
                q.setSource(d.source());
            }
            case FACT, STORY -> {
                // у FACT и STORY деталей нет: текст -> content, изображение -> image_ids,
                // ссылка на источник -> sources
            }
            case CUSTOM -> {
                var d = req.customDetails();
                if (d == null) {
                    throw badRequest("Для типа CUSTOM обязательно поле custom_details");
                }
                CustomDetail c = card.getCustomDetails();
                if (c == null) {
                    c = new CustomDetail();
                    c.setCard(card);
                    card.setCustomDetails(c);
                }
                String payload = requireValidJson(d.payload());
                try {
                    CustomDocValidator.validate(payload, true); // зеркало правил фронтенд-редактора, картинки разрешены
                } catch (IllegalArgumentException e) {
                    throw badRequest("custom_details.payload: %s".formatted(e.getMessage()));
                }
                c.setPayload(payload);
            }
        }

        // источники
        card.getSources().clear();
        if (req.sources() != null) {
            req.sources().forEach(s -> card.getSources().add(CardSource.builder()
                    .card(card)
                    .title(s.title())
                    .url(s.url())
                    .build()));
        }

        // картинки: НЕ clear()+rebuild — при повторном добавлении тех же ассетов
        // Hibernate выполняет INSERT раньше DELETE по коллекции и падает
        // с NonUniqueObjectException (500) на PK card_assets.
        // Вместо этого синхронизируем коллекцию: оставляем существующие,
        // удаляем отвязанные, добавляем только новые.
        var desiredImageIds = req.imageIds() == null ? List.<String>of() : req.imageIds().stream().distinct().toList();
        card.getCardAssets().removeIf(ca -> !desiredImageIds.contains(ca.getAsset().getId()));
        for (String assetId : desiredImageIds) {
            boolean alreadyLinked = card.getCardAssets().stream()
                    .anyMatch(ca -> ca.getAsset().getId().equals(assetId));
            if (!alreadyLinked) {
                card.getCardAssets().add(CardAsset.builder()
                        .card(card)
                        .asset(requireAsset(assetId))
                        .build());
            }
        }

        // теги: заменяются целиком, неизвестные создаются на лету
        card.getTags().clear();
        if (req.tags() != null) {
            req.tags().stream().map(this::normalizeTag).distinct().forEach(name ->
                    card.getTags().add(tagRepository.findByNameIgnoreCase(name)
                            .orElseGet(() -> tagRepository.save(Tag.builder().name(name).build()))));
        }
        return card;
    }

    /** Тримминг и схлопывание пробелов. */
    private String normalizeTag(String name) {
        String normalized = name == null ? "" : name.trim().replaceAll("\\s+", " ");
        if (normalized.isEmpty()) {
            throw badRequest("Тег не может быть пустым");
        }
        if (normalized.length() > 100) {
            throw badRequest("Тег длиннее 100 символов");
        }
        return normalized;
    }

    private Asset requireAsset(String assetId) {
        return assetRepository.findById(assetId)
                .orElseThrow(() -> badRequest("Ассет с id=%s не найден".formatted(assetId)));
    }

    /** Проверяет, что строка — абсолютный http(s)-адрес, и возвращает её. */
    private static String requireValidHttpUrl(String url, String field) {
        java.net.URI uri;
        try {
            uri = new java.net.URI(url.trim());
        } catch (java.net.URISyntaxException e) {
            throw badRequest("%s должен быть корректным URL: '%s'".formatted(field, url));
        }
        String scheme = uri.getScheme();
        if (scheme == null || uri.getHost() == null
                || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))) {
            throw badRequest("%s должен быть абсолютным http(s)-адресом: '%s'".formatted(field, url));
        }
        return url.trim();
    }

    /** Проверяет, что строка — валидный JSON, и возвращает её. */
    private static String requireValidJson(String payload) {
        try {
            new com.fasterxml.jackson.databind.ObjectMapper().readTree(payload);
        } catch (Exception e) {
            throw badRequest("custom_details.payload должен быть валидным JSON: %s".formatted(e.getMessage()));
        }
        return payload;
    }

    /** sha256 от type, school_id, title, content — по схеме БД. */
    private static String computeHash(CardUpsertRequest req) {
        String data = "%s|%s|%s|%s".formatted(
                req.parsedType().name(),
                req.schoolId() != null ? req.schoolId().toString() : "",
                req.title().trim(),
                req.content());
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(data.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 недоступен", e);
        }
    }

    private static ResponseStatusException notFound(UUID id) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Карточка с id=%s не найдена".formatted(id));
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
