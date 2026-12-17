package ru.tpu.welcomtpu.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonRawValue;
import ru.tpu.welcomtpu.model.CardRevision;

import java.time.Instant;

/**
 * Запись истории изменений карточки. snapshot — исходный JSON состояния карточки.
 */
public record CardRevisionDto(
        Long id,
        String action,
        @JsonProperty("changed_by_user_id") Long changedByUserId,
        @JsonProperty("changed_by_username") String changedByUsername,
        @JsonProperty("created_at") Instant createdAt,
        @JsonRawValue String snapshot
) {
    public static CardRevisionDto from(CardRevision r) {
        return new CardRevisionDto(r.getId(), r.getAction(), r.getChangedByUserId(),
                r.getChangedByUsername(), r.getCreatedAt(), r.getSnapshot());
    }
}
