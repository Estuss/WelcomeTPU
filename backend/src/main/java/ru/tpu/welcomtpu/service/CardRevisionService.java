package ru.tpu.welcomtpu.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import ru.tpu.welcomtpu.auth.JwtService.AuthUser;
import ru.tpu.welcomtpu.dto.AdminCardDto;
import ru.tpu.welcomtpu.model.Card;
import ru.tpu.welcomtpu.model.CardRevision;
import ru.tpu.welcomtpu.repository.CardRevisionRepository;

import java.util.List;

/**
 * Writes a card revision (full snapshot) after each admin action.
 * Keeps at most history.max-revisions rows in total (oldest are deleted).
 */
@Service
public class CardRevisionService {

    public static final String CREATE = "CREATE";
    public static final String UPDATE = "UPDATE";
    public static final String PUBLISH = "PUBLISH";
    public static final String UNPUBLISH = "UNPUBLISH";
    public static final String ATTACH_IMAGE = "ATTACH_IMAGE";
    public static final String ATTACH_VIDEO = "ATTACH_VIDEO";
    public static final String DETACH_IMAGE = "DETACH_IMAGE";
    public static final String DELETE = "DELETE";

    private final CardRevisionRepository repository;
    private final tools.jackson.databind.ObjectMapper mapper;

    @Value("${history.max-revisions:1000}")
    private int maxRevisions;

    public CardRevisionService(CardRevisionRepository repository, tools.jackson.databind.ObjectMapper mapper) {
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
            enforceCap();
        } catch (Exception e) {
            throw new IllegalStateException("Не удалось записать историю карточки", e);
        }
    }

    /** Delete oldest revisions beyond the global cap. Returns deleted count. */
    public long enforceCap() {
        if (maxRevisions <= 0) {
            return 0;
        }
        long total = repository.count();
        if (total > maxRevisions) {
            List<Long> oldest = repository.findOldestIds(total - maxRevisions);
            repository.deleteAllByIdInBatch(oldest);
            return oldest.size();
        }
        return 0;
    }
}
