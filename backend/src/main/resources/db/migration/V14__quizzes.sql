-- Quiz (опросник) для рекомендации школы/направления.
-- payload — JSON-документ: вопросы, варианты ответов и очки за школу.
-- Подход "по очкам": каждый ответ начисляет баллы школам, результат — сортировка.
CREATE TABLE quizzes (
    id          BIGSERIAL PRIMARY KEY,
    title       VARCHAR(255) NOT NULL,
    payload     JSONB NOT NULL,
    created_at  TIMESTAMP NOT NULL DEFAULT now(),
    updated_at  TIMESTAMP NOT NULL DEFAULT now()
);
