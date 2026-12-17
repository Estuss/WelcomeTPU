package ru.tpu.welcomtpu.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

/** Администратор приложения (кроме стартовых из env-конфига). */
@Entity
@Table(name = "admins")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdminUser {

    /** user_id из единой авторизации ТПУ. */
    @Id
    private Long userId;

    @Column(length = 255)
    private String username;

    @Column(name = "added_by_user_id")
    private Long addedByUserId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
