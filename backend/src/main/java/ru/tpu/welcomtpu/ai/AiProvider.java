package ru.tpu.welcomtpu.ai;

import java.util.List;

/**
 * Точка интеграции с LLM-провайдером. Новый провайдер = реализация этого интерфейса
 * + @ConditionalOnProperty(name = "ai.provider", havingValue = "...") + значение в конфиге.
 */
public interface AiProvider {

    /**
     * Векторизация текстов. Порядок результатов соответствует порядку входных строк.
     * Размерность векторов должна совпадать с ai.embedding-dimensions.
     */
    List<float[]> embed(List<String> texts);

    /** Один запрос к чат-модели: системный промпт + сообщение пользователя. */
    String chat(String systemPrompt, String userPrompt);
}
