package ru.tpu.welcomtpu.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import ru.tpu.welcomtpu.auth.JwtService;
import ru.tpu.welcomtpu.dto.AssetDto;
import ru.tpu.welcomtpu.model.Asset;
import ru.tpu.welcomtpu.model.Card;
import ru.tpu.welcomtpu.model.CardAsset;
import ru.tpu.welcomtpu.repository.CardRepository;
import ru.tpu.welcomtpu.service.AssetService;
import ru.tpu.welcomtpu.service.CardRevisionService;

import java.util.UUID;

/**
 * Изображения карточек: POST / DELETE /api/v1/admin/cards/{cardId}/images.
 * Файлы пишутся в ./uploads/{assetId}.{ext}, отдаются через /assets/**.
 */
@RestController
@RequestMapping("/api/v1/admin/cards/{cardId}/images")
@RequiredArgsConstructor
public class CardImagesController {

    private final CardRepository cardRepository;
    private final CardRevisionService revisionService;
    private final AssetService assetService;

    /**
     * POST — загрузить картинку и привязать к карточке. 201 Created.
     */
    @PostMapping
    @Transactional
    public AssetDto upload(@PathVariable UUID cardId,
                           @RequestParam("file") MultipartFile file,
                           @RequestParam(name = "alt_text", required = false) String altText,
                           @RequestAttribute("auth.user") JwtService.AuthUser actor) {
        Card card = cardRepository.findById(cardId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Карточка с id=%s не найдена".formatted(cardId)));

        Asset asset = assetService.store(file, altText);

        // Повторная загрузка того же файла — не ошибка, а починка: возвращаем ассет как есть.
        boolean attached = card.getCardAssets().stream()
                .anyMatch(ca -> ca.getAsset().getId().equals(asset.getId()));
        if (!attached) {
            card.getCardAssets().add(CardAsset.builder().card(card).asset(asset).build());
            cardRepository.save(card);
            revisionService.record(card, CardRevisionService.ATTACH_IMAGE, actor);
        }
        return AssetDto.from(asset);
    }

    /**
     * DELETE /{assetId} — отвязать картинку от карточки. 204.
     */
    @DeleteMapping("/{assetId}")
    @Transactional
    public ResponseEntity<Void> delete(@PathVariable UUID cardId, @PathVariable String assetId,
                                       @RequestAttribute("auth.user") JwtService.AuthUser actor) {
        Card card = cardRepository.findById(cardId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Карточка с id=%s не найдена".formatted(cardId)));
        boolean removed = card.getCardAssets()
                .removeIf(ca -> ca.getAsset().getId().equals(assetId));
        if (!removed) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Изображение %s не привязано к карточке %s".formatted(assetId, cardId));
        }
        cardRepository.save(card);
        revisionService.record(card, CardRevisionService.DETACH_IMAGE, actor);
        return ResponseEntity.noContent().build();
    }

}
