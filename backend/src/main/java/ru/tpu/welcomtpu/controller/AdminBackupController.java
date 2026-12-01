package ru.tpu.welcomtpu.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.tpu.welcomtpu.service.DatabaseBackupService;

import java.io.IOException;
import java.io.StringWriter;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

/**
 * GET /api/v1/admin/backup — скачать резервную копию БД (.sql).
 * Доступ ограничен AdminAuthFilter'ом (только админы).
 */
@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class AdminBackupController {

    private final DatabaseBackupService backupService;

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
}
