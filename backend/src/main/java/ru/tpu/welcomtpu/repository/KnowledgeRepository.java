package ru.tpu.welcomtpu.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

/**
 * Доступ к таблице ai_knowledge (векторный индекс RAG-ассистента).
 * JdbcTemplate вместо JPA: у Hibernate нет типа для pgvector,
 * а поиск всё равно делается нативным оператором <=>.
 */
@Repository
public class KnowledgeRepository {

    public record Hit(String entityType, UUID cardId, Long schoolId, String title, String body, double score) {}

    private final JdbcTemplate jdbc;

    public KnowledgeRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Вставка/обновление записи индекса. Для CARD school_id может быть null (карточка о ТПУ в целом). */
    public void upsertCard(UUID cardId, Long schoolId, String title, String body, float[] embedding) {
        jdbc.update("""
                INSERT INTO ai_knowledge (entity_type, card_id, school_id, title, body, embedding, updated_at)
                VALUES ('CARD', ?, ?, ?, ?, CAST(? AS vector), now())
                ON CONFLICT (card_id) WHERE entity_type = 'CARD' DO UPDATE
                SET school_id = EXCLUDED.school_id, title = EXCLUDED.title,
                    body = EXCLUDED.body, embedding = EXCLUDED.embedding, updated_at = now()
                """,
                cardId, schoolId, title, body, vectorLiteral(embedding));
    }

    public void upsertSchool(long schoolId, String title, String body, float[] embedding) {
        jdbc.update("""
                INSERT INTO ai_knowledge (entity_type, school_id, title, body, embedding, updated_at)
                VALUES ('SCHOOL', ?, ?, ?, CAST(? AS vector), now())
                ON CONFLICT (school_id) WHERE entity_type = 'SCHOOL' DO UPDATE
                SET title = EXCLUDED.title, body = EXCLUDED.body,
                    embedding = EXCLUDED.embedding, updated_at = now()
                """,
                schoolId, title, body, vectorLiteral(embedding));
    }

    public void deleteCard(UUID cardId) {
        jdbc.update("DELETE FROM ai_knowledge WHERE entity_type = 'CARD' AND card_id = ?", cardId);
    }

    public void deleteSchool(long schoolId) {
        jdbc.update("DELETE FROM ai_knowledge WHERE entity_type = 'SCHOOL' AND school_id = ?", schoolId);
    }

    public boolean cardIndexed(UUID cardId) {
        Boolean found = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM ai_knowledge WHERE entity_type = 'CARD' AND card_id = ?)",
                Boolean.class, cardId);
        return Boolean.TRUE.equals(found);
    }

    /**
     * Векторный поиск. Видимость соблюдается на уровне запроса:
     * карточки — только опубликованные и наступившие, школы видны всегда.
     */
    public List<Hit> search(float[] queryVector, int limit) {
        String vec = vectorLiteral(queryVector);
        return jdbc.query("""
                SELECT k.entity_type, k.card_id, k.school_id, k.title, k.body,
                       1 - (k.embedding <=> CAST(? AS vector)) AS score
                FROM ai_knowledge k
                LEFT JOIN cards c ON k.entity_type = 'CARD' AND c.id = k.card_id
                WHERE k.entity_type = 'SCHOOL'
                   OR (c.published_at IS NOT NULL
                       AND (c.publish_at IS NULL OR c.publish_at <= now()))
                ORDER BY k.embedding <=> CAST(? AS vector)
                LIMIT ?
                """,
                (rs, n) -> new Hit(rs.getString("entity_type"),
                        rs.getObject("card_id", UUID.class),
                        (Long) rs.getObject("school_id"),
                        rs.getString("title"),
                        rs.getString("body"),
                        rs.getDouble("score")),
                vec, vec, limit);
    }

    /** Данные карточки для векторизации (нативно, чтобы не тянуть ленивые связи JPA). */
    public record CardRow(UUID id, Long schoolId, String schoolName, String title, String content) {}

    public CardRow loadCard(UUID cardId) {
        return jdbc.query("""
                SELECT c.id, c.school_id, s.name AS school_name, c.title, c.content
                FROM cards c LEFT JOIN schools s ON s.id = c.school_id
                WHERE c.id = ?
                """,
                rs -> rs.next() ? new CardRow(rs.getObject("id", UUID.class),
                        (Long) rs.getObject("school_id"),
                        rs.getString("school_name"),
                        rs.getString("title"), rs.getString("content")) : null,
                cardId);
    }

    /** Все опубликованные и наступившие карточки (для полной переиндексации). */
    public List<CardRow> publishedCards() {
        return jdbc.query("""
                SELECT c.id, c.school_id, s.name AS school_name, c.title, c.content
                FROM cards c LEFT JOIN schools s ON s.id = c.school_id
                WHERE c.published_at IS NOT NULL
                  AND (c.publish_at IS NULL OR c.publish_at <= now())
                """,
                (rs, n) -> new CardRow(rs.getObject("id", UUID.class),
                        (Long) rs.getObject("school_id"),
                        rs.getString("school_name"),
                        rs.getString("title"), rs.getString("content")));
    }

    /** Данные школы для векторизации. */
    public record SchoolRow(long id, String name, String fullDescription) {}

    public SchoolRow loadSchool(long schoolId) {
        return jdbc.query("SELECT id, name, full_description FROM schools WHERE id = ?",
                rs -> rs.next() ? new SchoolRow(rs.getLong("id"), rs.getString("name"),
                        rs.getString("full_description")) : null,
                schoolId);
    }

    public List<SchoolRow> allSchools() {
        return jdbc.query("SELECT id, name, full_description FROM schools",
                (rs, n) -> new SchoolRow(rs.getLong("id"), rs.getString("name"),
                        rs.getString("full_description")));
    }

    /** Опубликованные и наступившие карточки, отсутствующие в индексе (эмбеддинг упал при сохранении). */
    public record PendingCard(UUID id, Long schoolId, String title, String content) {}

    public List<PendingCard> pendingCards() {
        return jdbc.query("""
                SELECT c.id, c.school_id, c.title, c.content FROM cards c
                WHERE c.published_at IS NOT NULL
                  AND (c.publish_at IS NULL OR c.publish_at <= now())
                  AND NOT EXISTS (SELECT 1 FROM ai_knowledge k
                                  WHERE k.entity_type = 'CARD' AND k.card_id = c.id)
                """,
                (rs, n) -> new PendingCard(rs.getObject("id", UUID.class),
                        (Long) rs.getObject("school_id"),
                        rs.getString("title"), rs.getString("content")));
    }

    /** Школы, отсутствующие в индексе. */
    public record PendingSchool(long id, String name, String fullDescription) {}

    public List<PendingSchool> pendingSchools() {
        return jdbc.query("""
                SELECT s.id, s.name, s.full_description FROM schools s
                WHERE NOT EXISTS (SELECT 1 FROM ai_knowledge k
                                  WHERE k.entity_type = 'SCHOOL' AND k.school_id = s.id)
                """,
                (rs, n) -> new PendingSchool(rs.getLong("id"),
                        rs.getString("name"), rs.getString("full_description")));
    }

    /**
     * Чистка «висящих» записей индекса: сущность удалена или карточка ушла в черновики.
     * Возвращает количество удалённых строк.
     */
    public int deleteStale() {
        return jdbc.update("""
                DELETE FROM ai_knowledge k
                WHERE (k.entity_type = 'CARD' AND (
                        NOT EXISTS (SELECT 1 FROM cards c WHERE c.id = k.card_id)
                        OR EXISTS (SELECT 1 FROM cards c WHERE c.id = k.card_id
                                   AND c.published_at IS NULL)))
                   OR (k.entity_type = 'SCHOOL' AND
                       NOT EXISTS (SELECT 1 FROM schools s WHERE s.id = k.school_id))
                """);
    }

    public long count() {
        Long n = jdbc.queryForObject("SELECT count(*) FROM ai_knowledge", Long.class);
        return n == null ? 0 : n;
    }

    /** Текстовое представление вектора для pgvector. */
    private static String vectorLiteral(float[] v) {
        StringBuilder sb = new StringBuilder(v.length * 8).append('[');
        for (int i = 0; i < v.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(v[i]);
        }
        return sb.append(']').toString();
    }
}
