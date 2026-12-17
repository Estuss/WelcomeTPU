package ru.tpu.welcomtpu.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.tpu.welcomtpu.model.CardRevision;

import java.util.List;
import java.util.UUID;

public interface CardRevisionRepository extends JpaRepository<CardRevision, Long> {

    List<CardRevision> findByCardIdOrderByCreatedAtDescIdDesc(UUID cardId);

    /** Ids only (snapshots are heavy), newest first. */
    @org.springframework.data.jpa.repository.Query("select r.id from CardRevision r where r.cardId = :cardId order by r.createdAt desc, r.id desc")
    List<Long> findIdsByCardIdOrderByNewestFirst(java.util.UUID cardId);

    /** Oldest ids for the global cap. */
    @org.springframework.data.jpa.repository.Query(value = "select id from card_revisions order by created_at asc, id asc limit :limit", nativeQuery = true)
    List<Long> findOldestIds(long limit);
}
