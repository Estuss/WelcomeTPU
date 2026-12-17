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
     * Контракт: возвращаются L2-нормализованные векторы (единиичная длина) —
     * см. l2normalize(); у части провайдеров API уже возвращает нормализованные,
     * повторная нормализация идемпотентна.
     */
    List<float[]> embed(List<String> texts);

    /** Один запрос к чат-модели: системный промпт + сообщение пользователя. */
    String chat(String systemPrompt, String userPrompt);

    /** L2-нормализация до единичной длины (нужна и для pgvector: cosine == L2). */
    static float[] l2normalize(float[] v) {
        double sum = 0;
        for (float x : v) sum += x * x;
        double norm = Math.sqrt(sum);
        if (norm <= 1e-12) {
            return v; // нулевой вектор не нормируем
        }
        float[] out = new float[v.length];
        for (int i = 0; i < v.length; i++) out[i] = (float) (v[i] / norm);
        return out;
    }
}
