package ru.tpu.welcomtpu.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.tpu.welcomtpu.model.Asset;
import ru.tpu.welcomtpu.repository.AssetRepository;
import ru.tpu.welcomtpu.repository.KnowledgeRepository;
import ru.tpu.welcomtpu.repository.TagRepository;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Ночная очистка «висящих» данных (по умолчанию в 03:00, cleanup.cron):
 * 1. история карточек — срез до history.max-revisions (если лимит уменьшили);
 * 2. хэштеги без карточек (подборки is_collection не трогаем);
 * 3. ассеты без привязок: помечаются orphan_since и удаляются спустя
 *    cleanup.asset-orphan-ttl-days (перепривязка снимает метку);
 * 4. догенерация миниатюр у старых ассетов;
 * 5. файлы в uploads без записи в БД старше суток (осиротевшие при сбоях записи).
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class MaintenanceJob {

    /** Orphan files younger than this are kept (upload may be in progress). */
    private static final Duration ORPHAN_FILE_MIN_AGE = Duration.ofHours(24);

    /** Все места, где может быть ссылка на ассет. */
    private static final String REFERENCED_IDS = """
            SELECT asset_id FROM card_assets
            UNION SELECT photo_asset_id FROM person_details WHERE photo_asset_id IS NOT NULL
            UNION SELECT asset_id FROM media_details WHERE asset_id IS NOT NULL
            UNION SELECT icon_asset_id FROM schools WHERE icon_asset_id IS NOT NULL
            UNION SELECT asset_id FROM school_assets
            """;

    private final CardRevisionService revisionService;
    private final TagRepository tagRepository;
    private final AssetRepository assetRepository;
    private final AssetService assetService;
    private final AssistantService assistantService;
    private final KnowledgeRepository knowledge;
    private final JdbcTemplate jdbcTemplate;

    @Value("${uploads.dir:uploads}")
    private String uploadsDir;

    @Value("${cleanup.asset-orphan-ttl-days:7}")
    private int assetOrphanTtlDays;

    @Scheduled(cron = "${cleanup.cron:0 0 3 * * *}")
    @Transactional
    public void nightlyCleanup() {
        long revisionsDeleted = revisionService.enforceCap();
        int tagsDeleted = tagRepository.deleteOrphanHashtags();
        int[] orphanAssets = cleanupOrphanAssets();
        var thumbs = assetService.backfillThumbnails();
        int filesDeleted = deleteOrphanFiles();

        log.info("nightly cleanup: history -{}, orphan hashtags -{}, assets marked {} restored {} deleted {}, thumbnails +{}/-{}, files -{}",
                revisionsDeleted, tagsDeleted, orphanAssets[0], orphanAssets[1], orphanAssets[2],
                thumbs.get("updated"), thumbs.get("failed"), filesDeleted);

        // RAG-индекс: доиндексация пропущенного (сбой эмбеддинга при сохранении) + чистка висящих записей
        long[] backfill = assistantService.backfill();
        int staleKnowledge = knowledge.deleteStale();
        if (backfill[0] > 0 || backfill[1] > 0 || staleKnowledge > 0) {
            log.info("nightly ai-knowledge: indexed {}, errors {}, stale removed {}",
                    backfill[0], backfill[1], staleKnowledge);
        }
    }

    /**
     * Ассеты без единой привязки: помечаем orphan_since, снимаем метку у снова
     * используемых, удаляем те, у кого метка старше TTL (если TTL > 0).
     * Возвращает {marked, restored, deleted}.
     */
    private int[] cleanupOrphanAssets() {
        int marked = jdbcTemplate.update(
                "UPDATE assets SET orphan_since = now() WHERE orphan_since IS NULL AND id NOT IN (" + REFERENCED_IDS + ")");
        int restored = jdbcTemplate.update(
                "UPDATE assets SET orphan_since = NULL WHERE orphan_since IS NOT NULL AND id IN (" + REFERENCED_IDS + ")");

        int deleted = 0;
        if (assetOrphanTtlDays > 0) {
            List<Asset> stale = jdbcTemplate.query(
                    "SELECT * FROM assets WHERE orphan_since IS NOT NULL AND orphan_since < now() - make_interval(days => ?)",
                    (rs, i) -> Asset.builder()
                            .id(rs.getString("id"))
                            .url(rs.getString("url"))
                            .thumbUrl(rs.getString("thumb_url"))
                            .build(),
                    assetOrphanTtlDays);
            for (Asset asset : stale) {
                AssetService.deleteFileByUrl(asset.getUrl());
                if (asset.getThumbUrl() != null) {
                    AssetService.deleteFileByUrl(asset.getThumbUrl());
                }
                jdbcTemplate.update("DELETE FROM assets WHERE id = ?", asset.getId());
                deleted++;
            }
        }
        return new int[]{marked, restored, deleted};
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
