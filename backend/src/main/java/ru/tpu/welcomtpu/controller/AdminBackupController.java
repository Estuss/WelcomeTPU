package ru.tpu.welcomtpu.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import ru.tpu.welcomtpu.service.CardBackupImportService;
import ru.tpu.welcomtpu.service.DatabaseBackupService;

import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * GET /api/v1/admin/backup — скачать резервную копию БД (.sql).
 * Доступ ограничен AdminAuthFilter'ом (только админы).
 */
@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class AdminBackupController {

    private final DatabaseBackupService backupService;
    private final CardBackupImportService cardImport;

    @GetMapping("/backup")
    public ResponseEntity<byte[]> backup() {
        StringWriter out = new StringWriter();
        try {
            backupService.dump(out);
        } catch (IOException e) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR,
                    "Не удалось сформировать дамп: " + e.getMessage(), e);
        }
        byte[] body = out.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);

        String filename = "welcomtpu-backup-%s.sql"
                .formatted(ZonedDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/sql"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(body);
    }

    @PostMapping(value = "/backup/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public CardBackupImportService.Result importCards(@RequestParam("file") MultipartFile file) throws IOException {
        return cardImport.importCards(file.getResource().getContentAsString(StandardCharsets.UTF_8));
    }

    /**
     * GET /api/v1/admin/backup/images — zip-архив всех загруженных картинок (./uploads).
     */
    @GetMapping("/backup/images")
    public ResponseEntity<org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody> imagesBackup() {
        Path uploads = Path.of("uploads");
        String filename = "welcomtpu-images-%s.zip"
                .formatted(ZonedDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")));

        org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody body = out -> {
            try (ZipOutputStream zip = new ZipOutputStream(out); Stream<Path> files = Files.exists(uploads)
                    ? Files.list(uploads)
                    : java.util.stream.Stream.empty()) {
                files.filter(Files::isRegularFile).forEach(file -> {
                    try {
                        zip.putNextEntry(new ZipEntry(file.getFileName().toString()));
                        Files.copy(file, zip);
                        zip.closeEntry();
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                });
            }
        };
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(body);
    }
}
