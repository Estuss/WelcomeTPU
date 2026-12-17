package ru.tpu.welcomtpu.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import ru.tpu.welcomtpu.model.Asset;
import ru.tpu.welcomtpu.repository.AssetRepository;
import ru.tpu.welcomtpu.repository.CardAssetRepository;
import ru.tpu.welcomtpu.repository.MediaDetailRepository;
import ru.tpu.welcomtpu.repository.PersonDetailRepository;
import ru.tpu.welcomtpu.repository.SchoolAssetRepository;
import ru.tpu.welcomtpu.repository.SchoolRepository;
import ru.tpu.welcomtpu.service.AssetService;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * POST /api/v1/admin/assets/backfill-thumbnails — сгенерировать миниатюры
 * для старых ассетов, у которых их нет (идемпотентно, пропускает готовые).
 * DELETE /api/v1/admin/assets/{assetId} — удалить ничей ассет (409, если ещё
 * где-то используется: карточки, персоны, медиа, школы). История карточек
 * хранит снимки и удаление не блокирует — она показывает «как было».
 */
@RestController
@RequestMapping("/api/v1/admin/assets")
@RequiredArgsConstructor
public class AdminAssetsController {

    private final AssetRepository assetRepository;
    private final AssetService assetService;
    private final CardAssetRepository cardAssetRepository;
    private final PersonDetailRepository personDetailRepository;
    private final MediaDetailRepository mediaDetailRepository;
    private final SchoolRepository schoolRepository;
    private final SchoolAssetRepository schoolAssetRepository;

    @PostMapping("/backfill-thumbnails")
    @ResponseStatus(HttpStatus.OK)
    @Transactional
    public Map<String, Integer> backfillThumbnails() {
        return assetService.backfillThumbnails();
    }

    /** DELETE — удалить ассет, если он нигде не используется. 204, 404, 409. */
    @DeleteMapping("/{assetId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void delete(@PathVariable String assetId) {
        Asset asset = assetRepository.findById(assetId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Ассет %s не найден".formatted(assetId)));

        List<String> usedIn = new ArrayList<>();
        if (cardAssetRepository.existsByAsset_Id(assetId)) {
            usedIn.add("карточки");
        }
        if (personDetailRepository.existsByPhoto_Id(assetId)) {
            usedIn.add("персоны");
        }
        if (mediaDetailRepository.existsByAsset_Id(assetId)) {
            usedIn.add("медиа-карточки");
        }
        if (schoolRepository.existsByIcon_Id(assetId)) {
            usedIn.add("иконка школы");
        }
        if (schoolAssetRepository.existsByAsset_Id(assetId)) {
            usedIn.add("фотографии школ");
        }
        if (!usedIn.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Ассет %s используется: %s — сначала отвяжите его".formatted(assetId, String.join(", ", usedIn)));
        }

        ru.tpu.welcomtpu.service.AssetService.deleteFileByUrl(asset.getUrl());
        if (asset.getThumbUrl() != null) {
            ru.tpu.welcomtpu.service.AssetService.deleteFileByUrl(asset.getThumbUrl());
        }
        assetRepository.delete(asset);
    }
}
