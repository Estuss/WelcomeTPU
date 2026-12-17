package ru.tpu.welcomtpu.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import ru.tpu.welcomtpu.model.Asset;
import ru.tpu.welcomtpu.repository.AssetRepository;
import ru.tpu.welcomtpu.service.AssetService;

import java.util.List;
import java.util.Map;

/**
 * POST /api/v1/admin/assets/backfill-thumbnails — сгенерировать миниатюры
 * для старых ассетов, у которых их нет (идемпотентно, пропускает готовые).
 */
@RestController
@RequestMapping("/api/v1/admin/assets")
@RequiredArgsConstructor
public class AdminAssetsController {

    private final AssetRepository assetRepository;
    private final AssetService assetService;

    @PostMapping("/backfill-thumbnails")
    @ResponseStatus(HttpStatus.OK)
    @Transactional
    public Map<String, Integer> backfillThumbnails() {
        List<Asset> pending = assetRepository.findAll().stream()
                .filter(a -> a.getThumbUrl() == null)
                .toList();
        int updated = 0;
        int failed = 0;
        for (Asset asset : pending) {
            try {
                assetService.generateThumbnail(asset);
                updated++;
            } catch (ResponseStatusException e) {
                // файл ассета потерян или битый — пропускаем, остальное продолжает генерироваться
                failed++;
            }
        }
        return Map.of("updated", updated, "failed", failed);
    }
}
