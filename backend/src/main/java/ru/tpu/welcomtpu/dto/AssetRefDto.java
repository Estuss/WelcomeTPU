package ru.tpu.welcomtpu.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import ru.tpu.welcomtpu.model.Asset;

/**
 * Краткое представление ассета (картинки) в ответах API.
 */
public record AssetRefDto(
        String id,
        String url,
        @JsonProperty("thumb_url") String thumbUrl,
        @JsonProperty("alt_text") String altText
) {
    public static AssetRefDto from(Asset a) {
        if (a == null) {
            return null;
        }
        return new AssetRefDto(a.getId(), a.getUrl(), a.getThumbUrl(), a.getAltText());
    }
}
