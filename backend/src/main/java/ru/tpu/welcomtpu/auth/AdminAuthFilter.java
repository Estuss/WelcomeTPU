package ru.tpu.welcomtpu.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import ru.tpu.welcomtpu.service.AdminUserService;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Защита /api/v1/admin/** с JWT-cookie access_token. Отдельный маршрут
 * создания черновиков Codex требует собственный токен интеграции.
 * 401 — нет/просрочен токен; 403 — токен валиден, но не админ.
 * Права проверяются по клейму JWT, стартовой конфигурации и таблице admins.
 */
@Component
@Order(AdminAuthFilter.ORDER)
@RequiredArgsConstructor
public class AdminAuthFilter extends OncePerRequestFilter {

    static final int ORDER = 2;
    public static final String CODEX_DRAFTS_PATH = "/api/v1/integrations/codex/card-drafts";
    public static final String CODEX_PHOTO_PATH = "/api/v1/integrations/codex/card-media/photo";
    public static final String CODEX_VIDEO_PATH = "/api/v1/integrations/codex/card-media/video";

    private final AuthController authController;
    private final AdminUserService adminUsers;

    @Value("${auth.codex-draft-token-sha256:}")
    private String codexDraftTokenHash;

    @Value("${auth.codex-media-token-sha256:}")
    private String codexMediaTokenHash;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String path = request.getServletPath();
        boolean drafts = CODEX_DRAFTS_PATH.equals(path);
        boolean media = CODEX_PHOTO_PATH.equals(path) || CODEX_VIDEO_PATH.equals(path);
        if ((drafts || media) && "POST".equals(request.getMethod())) {
            String tokenHash = drafts ? codexDraftTokenHash : codexMediaTokenHash;
            if (tokenHash.isBlank()) {
                response.sendError(HttpStatus.NOT_FOUND.value());
                return;
            }
            if (!validCodexToken(request.getHeader("Authorization"), tokenHash)) {
                response.sendError(HttpStatus.UNAUTHORIZED.value(), "Недействительный токен интеграции Codex");
                return;
            }
            request.setAttribute("auth.user", new JwtService.AuthUser(0, drafts ? "codex-mcp" : "codex-mcp-media", false));
            chain.doFilter(request, response);
            return;
        }

        boolean isAdminPath = path.startsWith("/api/v1/admin/");
        boolean isMe = path.equals("/api/v1/auth/me");

        if (isAdminPath || isMe) {
            var user = authController.currentUser(request);
            if (user.isEmpty()) {
                response.sendError(HttpStatus.UNAUTHORIZED.value(), "Нет действительной сессии");
                return;
            }
            var identity = user.get();
            boolean isAdmin = identity.admin() && adminUsers.isAdmin(identity.userId(), identity.username());
            if (isAdminPath && !isAdmin) {
                response.sendError(HttpStatus.FORBIDDEN.value(), "Доступ только для администраторов");
                return;
            }
            request.setAttribute("auth.user",
                    new JwtService.AuthUser(identity.userId(), identity.username(), isAdmin));
        }
        chain.doFilter(request, response);
    }

    private boolean validCodexToken(String authorization, String tokenHash) {
        if (authorization == null || !authorization.matches("Bearer [A-Za-z0-9_-]{43}")) {
            return false;
        }
        try {
            byte[] token = authorization.substring("Bearer ".length()).getBytes(StandardCharsets.US_ASCII);
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token);
            return MessageDigest.isEqual(digest, HexFormat.of().parseHex(tokenHash));
        } catch (IllegalArgumentException ex) {
            return false;
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 недоступен", ex);
        }
    }
}
