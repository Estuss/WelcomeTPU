package ru.tpu.welcomtpu.ai;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import ru.tpu.welcomtpu.config.AiProperties;

import java.util.List;
import java.util.Map;
import java.time.Duration;

/**
 * Провайдер по OpenAI-совместимому API (/embeddings, /chat/completions).
 * Так работает OpenAI, YandexGPT, GigaChat (compat), Ollama, vLLM и др. —
 * достаточно указать ai.base-url, ai.api-key и модели.
 *
 * Запросы/ответы собираем и разбираем через Map: сериализация вложенных
 * record-ов нестабильна в связке Jackson 3 + RestClient, а Map работает всегда.
 */
@Component
@ConditionalOnProperty(name = "ai.provider", havingValue = "openai-compat", matchIfMissing = true)
public class OpenAiCompatibleProvider implements AiProvider {

    private final AiProperties props;
    private final RestClient http;

    public OpenAiCompatibleProvider(AiProperties props) {
        this.props = props;
        // LLM-вызовы медленные (генерация контента может занять минуты) — нужен явный read timeout
        java.net.http.HttpClient httpClient = java.net.http.HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        var factory = new org.springframework.http.client.JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(props.timeoutSeconds()));
        this.http = RestClient.builder()
                .baseUrl(props.baseUrl() == null ? "" : props.baseUrl())
                .requestFactory(factory)
                .defaultHeader("Authorization", "Bearer " + (props.apiKey() == null ? "" : props.apiKey()))
                .build();
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<float[]> embed(List<String> texts) {
        Map<String, Object> resp = http.post()
                .uri("/embeddings")
                .body(Map.of("model", props.embeddingModel(), "input", texts))
                .retrieve()
                .body(Map.class);
        List<Map<String, Object>> data = resp == null ? null : (List<Map<String, Object>>) resp.get("data");
        if (data == null || data.size() != texts.size()) {
            throw new IllegalStateException("Некорректный ответ /embeddings");
        }
        return data.stream()
                .map(d -> {
                    List<Number> v = (List<Number>) d.get("embedding");
                    float[] arr = new float[v.size()];
                    for (int i = 0; i < arr.length; i++) arr[i] = v.get(i).floatValue();
                    // контракт AiProvider: единичная длина (некоторые провайдеры отдают ненормированные)
                    return AiProvider.l2normalize(arr);
                })
                .toList();
    }

    @Override
    @SuppressWarnings("unchecked")
    public String chat(String systemPrompt, String userPrompt) {
        Map<String, Object> resp = http.post()
                .uri("/chat/completions")
                .body(Map.of("model", props.chatModel(), "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userPrompt))))
                .retrieve()
                .body(Map.class);
        List<Map<String, Object>> choices = resp == null ? null : (List<Map<String, Object>>) resp.get("choices");
        if (choices == null || choices.isEmpty()) {
            throw new IllegalStateException("Некорректный ответ /chat/completions");
        }
        Map<String, Object> message = (Map<String, Object>) choices.get(0).get("message");
        Object content = message == null ? null : message.get("content");
        if (!(content instanceof String s) || s.isBlank()) {
            throw new IllegalStateException("Пустой ответ чат-модели");
        }
        return s;
    }
}
