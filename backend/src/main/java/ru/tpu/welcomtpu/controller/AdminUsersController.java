package ru.tpu.welcomtpu.controller;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import ru.tpu.welcomtpu.auth.JwtService.AuthUser;
import ru.tpu.welcomtpu.auth.TpuOAuthService;
import ru.tpu.welcomtpu.model.AdminUser;
import ru.tpu.welcomtpu.repository.AdminUserRepository;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/**
 * Управление администраторами: GET/POST/DELETE /api/v1/admin/admins.
 * Стартовые админы из env-конфига остаются доступными всегда.
 */
@RestController
@RequestMapping("/api/v1/admin/admins")
@RequiredArgsConstructor
public class AdminUsersController {

    private final AdminUserRepository adminRepository;
    private final TpuOAuthService oauth;

    public record AdminDto(
            @JsonProperty("user_id") String userId,
            String username,
            @JsonProperty("added_by_user_id") Long addedByUserId,
            @JsonProperty("created_at") Instant createdAt,
            boolean configured
    ) {
        public static AdminDto from(AdminUser a) {
            return new AdminDto(a.getUserId().toString(), a.getUsername(), a.getAddedByUserId(), a.getCreatedAt(), false);
        }
    }

    public record AddAdminRequest(
            @NotNull @JsonProperty("user_id") String userId,
            String username
    ) {
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<AdminDto> list(@RequestAttribute("auth.user") AuthUser actor) {
        var known = new TreeMap<Long, AdminDto>();
        adminRepository.findAll().forEach(admin -> known.put(admin.getUserId(), AdminDto.from(admin)));
        oauth.configuredAdminIds().forEach(id -> known.put(id,
                new AdminDto(id.toString(), id == actor.userId() ? actor.username() : null, null, null, true)));

        var usernames = oauth.configuredAdminUsernames();
        if (actor.username() != null && usernames.contains(actor.username())) {
            known.put(actor.userId(),
                    new AdminDto(Long.toString(actor.userId()), actor.username(), null, null, true));
        }
        var result = new ArrayList<>(known.values());
        usernames.stream().sorted().filter(username -> !username.equals(actor.username()))
                .forEach(username -> result.add(new AdminDto(null, username, null, null, true)));
        return result;
    }

    /** POST — добавить админа по user_id ТПУ. 201, 409 — уже админ. */
    @PostMapping
    @Transactional
    public ResponseEntity<AdminDto> add(@RequestBody AddAdminRequest req,
                                        @RequestAttribute("auth.user") AuthUser actor) {
        if (req.userId() == null || !req.userId().matches("[1-9][0-9]{0,18}")) {
            throw badRequest("user_id обязателен и должен быть положительным");
        }
        long userId;
        try {
            userId = Long.parseLong(req.userId());
        } catch (NumberFormatException exception) {
            throw badRequest("user_id вне допустимого диапазона");
        }
        if (oauth.configuredAdminIds().contains(userId) || adminRepository.existsById(userId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Пользователь %d уже администратор".formatted(userId));
        }
        AdminUser saved = adminRepository.save(AdminUser.builder()
                .userId(userId)
                .username(req.username())
                .addedByUserId(actor.userId())
                .build());
        return ResponseEntity.created(URI.create("/api/v1/admin/admins/" + saved.getUserId()))
                .body(AdminDto.from(saved));
    }

    /** DELETE /{userId} — убрать админа. 204, 400 — самоудаление, 404 — не найден. */
    @DeleteMapping("/{userId}")
    @Transactional
    public ResponseEntity<Void> delete(@PathVariable Long userId,
                                       @RequestAttribute("auth.user") AuthUser actor) {
        if (userId.equals(actor.userId())) {
            throw badRequest("Нельзя убрать самого себя из администраторов");
        }
        if (oauth.configuredAdminIds().contains(userId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Этот администратор задан в конфигурации");
        }
        if (!adminRepository.existsById(userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Администратор с user_id=%d не найден".formatted(userId));
        }
        adminRepository.deleteById(userId);
        return ResponseEntity.noContent().build();
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
