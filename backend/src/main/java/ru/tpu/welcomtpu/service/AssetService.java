package ru.tpu.welcomtpu.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import ru.tpu.welcomtpu.model.Asset;
import ru.tpu.welcomtpu.repository.AssetRepository;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Общая логика загрузки изображений (карточки и школы): валидация, сохранение файла
 * в ./uploads/{assetId}.{ext} (assetId = sha256 содержимого) и генерация миниатюры
 * ./uploads/{assetId}_thumb.{ext} для быстрой загрузки на фронте.
 * WebP читается через плагин TwelveMonkeys (imageio-webp).
 */
@Service
public class AssetService {

    private static final long MAX_SIZE_BYTES = 10 * 1024 * 1024; // 10 МБ
    private static final Set<String> ALLOWED_MIME_TYPES = Set.of("image/jpeg", "image/png", "image/webp");
    private static final Map<String, String> EXTENSIONS = Map.of(
            "image/jpeg", "jpg", "image/png", "png", "image/webp", "webp");
    private static final int THUMB_MAX_DIM = 640;

    private final AssetRepository assetRepository;

    public AssetService(AssetRepository assetRepository) {
        this.assetRepository = assetRepository;
    }

    /**
     * Валидирует файл, сохраняет оригинал и миниатюру. Повторная загрузка того же
     * содержимого (тот же sha256) не ошибка: восстанавливаем потерянные файлы
     * и дозаполняем миниатюру. Возвращает ассет без привязки к сущности-владельцу.
     */
    @Transactional
    public Asset store(MultipartFile file, String altText) {
        if (file == null || file.isEmpty()) {
            throw badRequest("Файл 'file' обязателен");
        }
        if (file.getSize() > MAX_SIZE_BYTES) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Файл больше 10 МБ");
        }
        String mimeType = file.getContentType();
        if (mimeType == null || !ALLOWED_MIME_TYPES.contains(mimeType)) {
            throw badRequest("Не изображение или неподдерживаемый формат '%s'. Разрешено: image/jpeg, image/png, image/webp"
                    .formatted(mimeType));
        }
        if (altText != null && altText.length() > 512) {
            throw badRequest("alt_text длиннее 512 символов");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw badRequest("Не удалось прочитать файл");
        }
        BufferedImage image = decode(bytes);
        int width = image.getWidth();
        int height = image.getHeight();

        String assetId = sha256Hex(bytes);
        Asset asset = assetRepository.findById(assetId).orElseGet(() -> {
            String ext = EXTENSIONS.get(mimeType);
            writeFile(Path.of("uploads", assetId + "." + ext), bytes);
            return assetRepository.saveAndFlush(Asset.builder()
                    .id(assetId)
                    .url("/assets/" + assetId + "." + ext)
                    .mimeType(mimeType)
                    .sizeBytes((long) bytes.length)
                    .width(width)
                    .height(height)
                    .altText(altText)
                    .build());
        });

        // Файл мог быть потерян при пересоздании контейнера (uploads-volume).
        // Тот же контент -> тот же sha256 -> та же запись в БД, чиним файл на диске.
        String existingExt = asset.getUrl().substring(asset.getUrl().lastIndexOf('.') + 1);
        Path original = Path.of("uploads", assetId + "." + existingExt);
        if (Files.notExists(original)) {
            writeFile(original, bytes);
        }

        // Миниатюра: у новых ассетов создаётся сразу, у старых — досоздаётся при
        // повторной загрузке или через POST /api/v1/admin/assets/backfill-thumbnails.
        if (asset.getThumbUrl() == null) {
            generateThumbnail(asset, image);
        }
        return asset;
    }

    /** Генерирует и сохраняет миниатюру, обновляет thumb_url. */
    @Transactional
    public void generateThumbnail(Asset asset) {
        if (asset.getThumbUrl() != null) {
            return;
        }
        BufferedImage image = decode(readOriginalFile(asset));
        generateThumbnail(asset, image);
    }

    /** Догенерирует миниатюры для старых ассетов. Идемпотентно. */
    @Transactional
    public Map<String, Integer> backfillThumbnails() {
        List<Asset> pending = assetRepository.findAll().stream()
                .filter(a -> a.getThumbUrl() == null)
                .toList();
        int updated = 0;
        int failed = 0;
        for (Asset asset : pending) {
            try {
                generateThumbnail(asset);
                updated++;
            } catch (ResponseStatusException e) {
                // файл ассета потерян или битый — пропускаем, остальное продолжает генерироваться
                failed++;
            }
        }
        return Map.of("updated", updated, "failed", failed);
    }

    private void generateThumbnail(Asset asset, BufferedImage image) {
        BufferedImage thumb = scaleDown(image, THUMB_MAX_DIM);
        boolean alpha = thumb.getColorModel().hasAlpha();
        String format = alpha ? "png" : "jpg";

        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        try {
            if (!ImageIO.write(thumb, format, out) || out.size() == 0) {
                throw new IllegalStateException("ImageIO не смог закодировать миниатюру");
            }
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Не удалось создать миниатюру", e);
        }

        String assetId = asset.getId();
        String thumbExt = alpha ? "png" : "jpg";
        String thumbUrl = "/assets/" + assetId + "_thumb." + thumbExt;
        writeFile(Path.of("uploads", assetId + "_thumb." + thumbExt), out.toByteArray());

        asset.setThumbUrl(thumbUrl);
        assetRepository.save(asset);
    }

    /** Уменьшает картинку до максимальной стороны maxDim (если она больше). */
    private static BufferedImage scaleDown(BufferedImage src, int maxDim) {
        int w = src.getWidth();
        int h = src.getHeight();
        if (w <= maxDim && h <= maxDim) {
            return src;
        }
        double scale = Math.min((double) maxDim / w, (double) maxDim / h);
        int tw = Math.max(1, (int) Math.round(w * scale));
        int th = Math.max(1, (int) Math.round(h * scale));
        BufferedImage target = new BufferedImage(tw, th, src.getColorModel().hasAlpha()
                ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D g = target.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(src, 0, 0, tw, th, null);
        } finally {
            g.dispose();
        }
        return target;
    }

    /** Декодирует изображение; webp поддержан плагином imageio-webp. */
    private static BufferedImage decode(byte[] bytes) {
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
            if (image == null) {
                throw badRequest("Файл не является валидным изображением");
            }
            return image;
        } catch (IOException e) {
            throw badRequest("Файл не является валидным изображением");
        }
    }

    private byte[] readOriginalFile(Asset asset) {
        String name = asset.getUrl().substring(asset.getUrl().lastIndexOf('/') + 1);
        try {
            return Files.readAllBytes(Path.of("uploads", name));
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Файл ассета %s не найден в uploads".formatted(asset.getId()));
        }
    }

    private static void writeFile(Path target, byte[] bytes) {
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, bytes);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Не удалось сохранить файл");
        }
    }

    /** Файл ассета (оригинал/миниатюра) по url вида /assets/<name>; ошибки глотаются. */
    public static void deleteFileByUrl(String url) {
        String name = url.substring(url.lastIndexOf('/') + 1);
        try {
            Files.deleteIfExists(Path.of("uploads", name));
        } catch (Exception e) {
            // файл уже потерян — не мешаем удалению записи
        }
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 недоступен", e);
        }
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
