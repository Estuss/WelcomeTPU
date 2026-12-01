-- STORY-карточки не требуют отдельной таблицы деталей:
--   заголовок -> cards.title, текст истории -> cards.content,
--   изображение -> card_assets (image_ids), источник -> card_sources (sources).
-- Тип cards.type не ограничен constraint'ом, поэтому DDL для новых значений типа не нужен.

-- Произвольная карточка (WYSIWYG): JSON-документ для фронтенд-рендера.
CREATE TABLE custom_details (
    card_id  UUID PRIMARY KEY REFERENCES cards (id),
    payload  JSONB NOT NULL
);

CREATE INDEX idx_custom_details_payload ON custom_details USING gin (payload);
