package ru.tpu.welcomtpu.service;

import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import ru.tpu.welcomtpu.auth.JwtService.AuthUser;
import ru.tpu.welcomtpu.dto.AdminCardDto;
import ru.tpu.welcomtpu.model.Card;
import ru.tpu.welcomtpu.model.CardRevision;
import ru.tpu.welcomtpu.repository.CardRevisionRepository;

import java.util.List;
import java.util.UUID;

/**
 * Writes a card revision (full snapshot) after each admin action.
 * Keeps at most history.max-revisions per card (oldest are deleted).
 */
@Service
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

    @Value("${cards.history-max-revisions:50}")
    private int maxRevisions;

    public CardRevisionService(CardRevisionRepository repository, ObjectMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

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
            prune(card.getId());
        } catch (Exception e) {
            throw new IllegalStateException("Не удалось записать историю карточки", e);
        }
    }

    /** Delete oldest revisions beyond the per-card cap. */
    private void prune(UUID cardId) {
        if (maxRevisions <= 0) {
            return;
        }
        List<Long> ids = repository.findIdsByCardIdOrderByNewestFirst(cardId);
        if (ids.size() > maxRevisions) {
            repository.deleteAllByIdInBatch(ids.subList(maxRevisions, ids.size()));
        }
    }
}
