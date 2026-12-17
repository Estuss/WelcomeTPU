package ru.tpu.welcomtpu.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.tpu.welcomtpu.auth.JwtService.AuthUser;
import ru.tpu.welcomtpu.dto.AdminCardDto;
import ru.tpu.welcomtpu.model.Card;
import ru.tpu.welcomtpu.model.CardRevision;
import ru.tpu.welcomtpu.repository.CardRevisionRepository;

/**
 * Writes a card revision (full snapshot) after each admin action.
 */
@Service
@RequiredArgsConstructor
public class CardRevisionService {

    public static final String CREATE = "CREATE";
    public static final String UPDATE = "UPDATE";
    public static final String PUBLISH = "PUBLISH";
    public static final String UNPUBLISH = "UNPUBLISH";
    public static final String ATTACH_IMAGE = "ATTACH_IMAGE";
    public static final String DETACH_IMAGE = "DETACH_IMAGE";
    public static final String DELETE = "DELETE";

    private final CardRevisionRepository repository;
    private final ObjectMapper mapper;

    /** Snapshot must be taken after the change is applied (within the same transaction). */
    public void record(Card card, String action, AuthUser actor) {
        try {
            repository.save(CardRevision.builder()
                    .cardId(card.getId())
                    .action(action)
                    .changedByUserId(actor != null ? actor.userId() : null)
                    .changedByUsername(actor != null ? actor.username() : null)
                    .snapshot(mapper.writeValueAsString(AdminCardDto.from(card)))
                    .build());
        } catch (Exception e) {
            throw new IllegalStateException("Не удалось записать историю карточки", e);
        }
    }
}
