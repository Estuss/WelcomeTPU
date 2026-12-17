package ru.tpu.welcomtpu.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Настройки RAG-ассистента. Все переменные окружения см. в application.properties (ai.*).
 *
 * @param enabled            выключатель фичи целиком (по умолчанию false)
 * @param provider           реализация AiProvider; новый провайдер = новый класс + это значение
 * @param baseUrl            OpenAI-совместимый API (…/v1)
 * @param apiKey             ключ провайдера
 * @param chatModel          модель для генерации ответа
 * @param embeddingModel     модель для векторизации
 * @param embeddingDimensions размерность вектора; должна совпадать с миграцией (vector(1536))
 * @param topK               сколько фрагментов базы знаний подтягивать в контекст
 * @param minScore           минимальная косинусная близость, ниже которой считаем, что ответа в базе нет
 * @param maxContextChars    суммарный лимит символов контекста в промпте
 * @param timeoutSeconds     таймаут чтения ответа провайдера (генерации бывают долгими)
 */
@ConfigurationProperties(prefix = "ai")
public record AiProperties(
        boolean enabled,
        String provider,
        String baseUrl,
        String apiKey,
        String chatModel,
        String embeddingModel,
        int embeddingDimensions,
        int topK,
        double minScore,
        int maxContextChars,
        int timeoutSeconds) {

    public AiProperties {
        if (provider == null || provider.isBlank()) provider = "openai-compat";
        if (embeddingDimensions <= 0) embeddingDimensions = 1536;
        if (topK <= 0) topK = 6;
        if (minScore <= 0) minScore = 0.30;
        if (maxContextChars <= 0) maxContextChars = 8000;
        if (timeoutSeconds <= 0) timeoutSeconds = 120;
    }
}
