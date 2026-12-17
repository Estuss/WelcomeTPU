package ru.tpu.welcomtpu.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.tpu.welcomtpu.repository.AdminUserRepository;
import ru.tpu.welcomtpu.auth.TpuOAuthService;

/**
 * Admin check: bootstrap env lists (oauth.tpu.ru config) OR the admins table.
 */
@Service
@RequiredArgsConstructor
public class AdminUserService {

    private final TpuOAuthService oauth;
    private final AdminUserRepository admins;

    public boolean isAdmin(long userId, String username) {
        return oauth.isAdmin(userId, username) || admins.existsById(userId);
    }

    /** Update stored username after login (if it changed on the TPU side). */
    @Transactional
    public void touchUsername(long userId, String username) {
        admins.findById(userId).ifPresent(a -> {
            if (username != null && !username.isBlank() && !username.equals(a.getUsername())) {
                a.setUsername(username);
                admins.save(a);
            }
        });
    }
}
