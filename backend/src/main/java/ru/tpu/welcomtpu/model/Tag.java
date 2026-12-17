package ru.tpu.welcomtpu.model;

import jakarta.persistence.*;
import lombok.*;

import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "tags")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Tag {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String name;

    /** Подборка (группа карточек) или обычный хэштег. */
    @Column(name = "is_collection", nullable = false)
    @Builder.Default
    private boolean isCollection = false;

    @ManyToMany(mappedBy = "tags")
    @Builder.Default
    private Set<ru.tpu.welcomtpu.model.Card> cards = new HashSet<>();
}
