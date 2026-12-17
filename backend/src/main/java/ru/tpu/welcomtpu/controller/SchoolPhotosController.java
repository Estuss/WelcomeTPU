package ru.tpu.welcomtpu.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import ru.tpu.welcomtpu.dto.AssetDto;
import ru.tpu.welcomtpu.model.Asset;
import ru.tpu.welcomtpu.model.School;
import ru.tpu.welcomtpu.model.SchoolAsset;
import ru.tpu.welcomtpu.repository.SchoolAssetRepository;
import ru.tpu.welcomtpu.repository.SchoolRepository;
import ru.tpu.welcomtpu.service.AssetService;


/**
 * Фотографии школ: POST / DELETE /api/v1/admin/schools/{schoolId}/photos.
 * Файлы пишутся в ./uploads/{assetId}.{ext}, отдаются через /assets/**.
 */
@RestController
@RequestMapping("/api/v1/admin/schools/{schoolId}/photos")
@RequiredArgsConstructor
public class SchoolPhotosController {

    private final SchoolRepository schoolRepository;
    private final SchoolAssetRepository schoolAssetRepository;
    private final AssetService assetService;

    /**
     * POST — загрузить фотографию и привязать к школе. 201 Created.
     */
    @PostMapping
    @Transactional
    public ResponseEntity<AssetDto> upload(@PathVariable Long schoolId,
                                           @RequestParam("file") MultipartFile file,
                                           @RequestParam(name = "alt_text", required = false) String altText) {
        School school = schoolRepository.findById(schoolId)
                .orElseThrow(() -> notFound(schoolId));

        Asset asset = assetService.store(file, altText);

        // Повторная загрузка того же файла — не ошибка, а починка: 200 и ассет как есть.
        boolean attached = school.getPhotos().stream()
                .anyMatch(sa -> sa.getAsset().getId().equals(asset.getId()));
        if (!attached) {
            int position = school.getPhotos().stream()
                    .mapToInt(SchoolAsset::getPosition)
                    .max()
                    .orElse(-1) + 1;
            school.getPhotos().add(SchoolAsset.builder().school(school).asset(asset).position(position).build());
            schoolRepository.save(school);
            return ResponseEntity.status(HttpStatus.CREATED).body(AssetDto.from(asset));
        }
        return ResponseEntity.ok(AssetDto.from(asset));
    }

    /**
     * DELETE /{assetId} — отвязать фотографию от школы. 204.
     */
    @DeleteMapping("/{assetId}")
    @Transactional
    public ResponseEntity<Void> delete(@PathVariable Long schoolId, @PathVariable String assetId) {
        School school = schoolRepository.findById(schoolId)
                .orElseThrow(() -> notFound(schoolId));
        boolean removed = school.getPhotos().removeIf(sa -> sa.getAsset().getId().equals(assetId));
        if (!removed) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Фотография %s не привязана к школе %d".formatted(assetId, schoolId));
        }
        schoolRepository.save(school);
        return ResponseEntity.noContent().build();
    }

    // ---------------------------------------------------------------------

    private static ResponseStatusException notFound(Long id) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Школа с id=%d не найдена".formatted(id));
    }
}
