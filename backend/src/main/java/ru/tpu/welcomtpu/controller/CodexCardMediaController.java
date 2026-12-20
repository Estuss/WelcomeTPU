package ru.tpu.welcomtpu.controller;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import ru.tpu.welcomtpu.auth.AdminAuthFilter;
import ru.tpu.welcomtpu.auth.JwtService.AuthUser;
import ru.tpu.welcomtpu.dto.AssetDto;
import ru.tpu.welcomtpu.repository.CardRepository;
import ru.tpu.welcomtpu.service.CardRevisionService;

import java.net.URI;
import java.util.Objects;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class CodexCardMediaController {
    private final CardImagesController images;
    private final CardRepository cards;
    private final JdbcTemplate jdbc;
    private final CardRevisionService revisions;

    @PostMapping(value = AdminAuthFilter.CODEX_PHOTO_PATH, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    public AssetDto attachPhoto(@RequestParam("card_id") UUID id, @RequestParam("file") MultipartFile file,
                                 @RequestParam(name = "alt_text", required = false) String altText,
                                 @RequestAttribute("auth.user") AuthUser actor) {
        lockCard(id);
        return images.upload(id, file, altText, actor);
    }

    public record VideoRequest(@JsonProperty("card_id") @NotNull UUID id, @NotBlank @Size(max = 1024) String url) {}
    public record VideoResult(@JsonProperty("card_id") UUID id, @JsonProperty("video_url") String url) {}

    @PostMapping(AdminAuthFilter.CODEX_VIDEO_PATH)
    @Transactional
    public VideoResult attachVideo(@Valid @RequestBody VideoRequest request, @RequestAttribute("auth.user") AuthUser actor) {
        String url = request.url().trim();
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException ex) {
            throw invalidUrl();
        }
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null) {
            throw invalidUrl();
        }
        lockCard(request.id());
        var card = cards.findById(request.id()).orElseThrow();
        if (!Objects.equals(url, card.getVideoUrl())) {
            jdbc.update("UPDATE cards SET video_url = ? WHERE id = ?", url, card.getId());
            card.setVideoUrl(url);
            revisions.record(card, CardRevisionService.ATTACH_VIDEO, actor);
        }
        return new VideoResult(card.getId(), url);
    }

    private void lockCard(UUID id) {
        if (jdbc.queryForList("SELECT id FROM cards WHERE id = ? FOR UPDATE", UUID.class, id).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Карточка не найдена");
        }
    }

    private static ResponseStatusException invalidUrl() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Укажите корректную ссылку HTTPS на видео");
    }
}
