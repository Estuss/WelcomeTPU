package ru.tpu.welcomtpu.controller;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.tpu.welcomtpu.model.Tag;
import ru.tpu.welcomtpu.repository.TagRepository;

import java.util.List;

/**
 * Публичный список тегов: GET /api/v1/tags?is_collection=true — для меню подборок.
 */
@RestController
@RequestMapping("/api/v1/tags")
@RequiredArgsConstructor
public class TagsController {

    private final TagRepository tagRepository;

    public record TagDto(Long id, String name, @JsonProperty("is_collection") boolean isCollection) {
        public static TagDto from(Tag t) {
            return new TagDto(t.getId(), t.getName(), t.isCollection());
        }
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<TagDto> list(@RequestParam(name = "is_collection", required = false) Boolean isCollection) {
        List<Tag> tags = tagRepository.findAll();
        if (isCollection != null) {
            tags = tags.stream().filter(t -> t.isCollection() == isCollection).toList();
        }
        return tags.stream().map(TagDto::from).toList();
    }
}
