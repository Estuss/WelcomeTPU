package ru.tpu.welcomtpu.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.tpu.welcomtpu.model.Asset;
import ru.tpu.welcomtpu.repository.AssetRepository;
import ru.tpu.welcomtpu.repository.TagRepository;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Ночная очистка «висящих» данных (по умолчанию в 03:00, cleanup.cron):
 * 1. история карточек — срез до history.max-revisions (если лимит уменьшили);
 * 2. хэштеги без карточек (подборки is_collection не трогаем);
 * 3. догенерация миниатюр у старых ассетов;
 * 4. файлы в uploads без записи в БД старше суток (осиротевшие при сбоях записи).
 * Ассеты сами по себе не удаляются автоматически: админ мог временно
 * отвязать картинку в процессе редактирования.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class MaintenanceJob {

    /** Orphan files younger than this are kept (upload may be in progress). */
    private static final Duration ORPHAN_FILE_MIN_AGE = Duration.ofHours(24);

    private final CardRevisionService revisionService;
    private final TagRepository tagRepository;
    private final AssetRepository assetRepository;
    private final AssetService assetService;

    @Value("${uploads.dir:uploads}")
    private String uploadsDir;

    @Scheduled(cron = "${cleanup.cron:0 0 3 * * *}")
    @Transactional
    public void nightlyCleanup() {
        long revisionsDeleted = revisionService.enforceCap();
        int tagsDeleted = tagRepository.deleteOrphanHashtags();
        var thumbs = assetService.backfillThumbnails();
        int filesDeleted = deleteOrphanFiles();

        log.info("nightly cleanup: history -{}, orphan hashtags -{}, thumbnails +{}/-{}, files -{}",
                revisionsDeleted, tagsDeleted, thumbs.get("updated"), thumbs.get("failed"), filesDeleted);
    }

    /** Файлы, на которые не ссылается ни одна запись assets, старше суток. */
    private int deleteOrphanFiles() {
        Set<String> referenced = new HashSet<>();
        for (Asset a : assetRepository.findAll()) {
            referenced.add(fileName(a.getUrl()));
            if (a.getThumbUrl() != null) {
                referenced.add(fileName(a.getThumbUrl()));
            }
        }
        Path dir = Path.of(uploadsDir);
        if (!Files.isDirectory(dir)) {
            return 0;
        }
        Instant cutoff = Instant.now().minus(ORPHAN_FILE_MIN_AGE);
        int deleted = 0;
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                if (referenced.contains(file.getFileName().toString())) {
                    continue;
                }
                FileTime modified = Files.getLastModifiedTime(file);
                if (modified.toInstant().isBefore(cutoff)) {
                    Files.deleteIfExists(file);
                    deleted++;
                }
            }
        } catch (Exception e) {
            log.warn("nightly cleanup: не удалось обойти uploads: {}", e.getMessage());
        }
        return deleted;
    }

    private static String fileName(String url) {
        return url.substring(url.lastIndexOf('/') + 1);
    }
}
