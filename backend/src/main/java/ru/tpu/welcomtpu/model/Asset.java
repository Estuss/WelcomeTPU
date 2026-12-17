package ru.tpu.welcomtpu.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "assets")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Asset {

    /** sha256 содержимого файла. */
    @Id
    @Column(length = 64)
    private String id;

    @Column(nullable = false, length = 1024)
    private String url;

    /** Миниатюра для быстрой загрузки (файл в uploads), null — не сгенерирована. */
    @Column(name = "thumb_url", length = 1024)
    private String thumbUrl;

    /** С какого момента ассет ничей (не привязан никуда); null — используется. Чистится ночным джобом. */
    @Column(name = "orphan_since")
    private Instant orphanSince;

    @Column(name = "mime_type", nullable = false, length = 50)
    private String mimeType;

    @Column(name = "size_bytes", nullable = false)
    private Long sizeBytes;

    @Column(nullable = false)
    private Integer width;

    @Column(nullable = false)
    private Integer height;

    @Column(name = "alt_text", length = 512)
    private String altText;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
