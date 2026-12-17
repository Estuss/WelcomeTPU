-- Векторный индекс для RAG-ассистента (вопрос-ответ по контенту портала).
-- Индексируются опубликованные карточки и описания школ.
-- Размерность вектора должна совпадать с ai.embedding-dimensions (по умолчанию 1536);
-- при смене модели эмбеддингов с другой размерностью нужна новая миграция + reindex.
CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE ai_knowledge (
    id          BIGSERIAL PRIMARY KEY,
    entity_type VARCHAR(16)  NOT NULL,          -- CARD | SCHOOL
    card_id     UUID,                           -- для CARD: id карточки
    school_id   BIGINT,                         -- для SCHOOL: id школы; для CARD: школа карточки (null для общих)
    title       TEXT         NOT NULL,
    body        TEXT         NOT NULL,          -- текст, который был векторизован
    embedding   vector(1536) NOT NULL,
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ai_knowledge_entity_check CHECK (
        (entity_type = 'CARD' AND card_id IS NOT NULL)
        OR (entity_type = 'SCHOOL' AND school_id IS NOT NULL))
);

CREATE UNIQUE INDEX ai_knowledge_card_uk   ON ai_knowledge (card_id)   WHERE entity_type = 'CARD';
CREATE UNIQUE INDEX ai_knowledge_school_uk ON ai_knowledge (school_id) WHERE entity_type = 'SCHOOL';

CREATE INDEX ai_knowledge_embedding_hnsw ON ai_knowledge USING hnsw (embedding vector_cosine_ops);
