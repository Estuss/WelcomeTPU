package ru.tpu.welcomtpu.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.tpu.welcomtpu.model.CardRevision;

import java.util.List;
import java.util.UUID;

public interface CardRevisionRepository extends JpaRepository<CardRevision, Long> {

    List<CardRevision> findByCardIdOrderByCreatedAtDescIdDesc(UUID cardId);
}
