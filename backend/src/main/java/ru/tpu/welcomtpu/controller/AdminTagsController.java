package ru.tpu.welcomtpu.controller;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import ru.tpu.welcomtpu.model.Tag;
import ru.tpu.welcomtpu.repository.TagRepository;

import java.util.List;

/**
 * Управление тегами: GET /api/v1/admin/tags, PATCH /api/v1/admin/tags/{id}
 * (пометить тег как подборку / снять пометку).
 */
@RestController
@RequestMapping("/api/v1/admin/tags")
@RequiredArgsConstructor
public class AdminTagsController {

    private final TagRepository tagRepository;

    public record TagAdminDto(
            Long id,
            String name,
            @JsonProperty("is_collection") boolean isCollection,
            @JsonProperty("card_count") long cardCount
    ) {
        public static TagAdminDto from(Tag t, long cardCount) {
            return new TagAdminDto(t.getId(), t.getName(), t.isCollection(), cardCount);
        }
    }

    public record UpdateTagRequest(@JsonProperty("is_collection") Boolean isCollection) {
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<TagAdminDto> list() {
        var counts = tagRepository.findCardCounts().stream()
                .collect(java.util.stream.Collectors.toMap(row -> (Long) row[0], row -> (Long) row[1]));
        return tagRepository.findAll().stream()
                .map(t -> TagAdminDto.from(t, counts.getOrDefault(t.getId(), 0L)))
                .toList();
    }

    @PatchMapping("/{id}")
    @Transactional
    public TagAdminDto update(@PathVariable Long id, @RequestBody UpdateTagRequest req) {
        Tag tag = tagRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Тег с id=%d не найден".formatted(id)));
        if (req.isCollection() != null) {
            tag.setCollection(req.isCollection());
        }
        Tag saved = tagRepository.saveAndFlush(tag);
        return TagAdminDto.from(saved, tagRepository.countCards(id));
    }
}
