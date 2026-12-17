package ru.tpu.welcomtpu.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import ru.tpu.welcomtpu.model.Tag;

import java.util.List;
import java.util.Optional;

public interface TagRepository extends JpaRepository<Tag, Long> {

    Optional<Tag> findByNameIgnoreCase(String name);

    /** Обычные хэштеги без карточек не нужны; подборки (is_collection) живут намеренно. */
    @Modifying
    @Query("delete from Tag t where t.isCollection = false and t.cards is empty")
    int deleteOrphanHashtags();

    /** Кол-во карточек по каждому тегу одним запросом. */
    @Query("select t.id, count(c) from Tag t left join t.cards c group by t.id")
    List<Object[]> findCardCounts();

    @Query("select count(c) from Tag t join t.cards c where t.id = :id")
    long countCards(long id);
}
