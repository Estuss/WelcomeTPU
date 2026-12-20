package ru.tpu.welcomtpu.auth;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import ru.tpu.welcomtpu.service.AdminUserService;

import java.util.Map;

/**
 * Эндпоинты аутентификации: /api/v1/auth/login, /callback, /me, /logout.
 */
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    public static final String COOKIE_NAME = "access_token";

    private final TpuOAuthService oauth;
    private final JwtService jwt;
    private final AdminUserService adminUsers;

    @Value("${auth.cookie.secure:false}")
    private boolean cookieSecure;
    @Value("${auth.success-redirect:/}")
    private String successRedirect;

    /**
     * GET /auth/login — URL страницы авторизации oauth.tpu.ru.
     */
    @GetMapping("/login")
    public Map<String, String> login() {
        return Map.of("authorization_url", oauth.buildAuthorizationUrl());
    }

    /**
     * GET /auth/callback?code&state — обмен code, выдача JWT-cookie, редирект.
     * 403 при невалидном state или не-админе.
     */
    @GetMapping("/callback")
    public void callback(@RequestParam(required = false) String code,
                         @RequestParam(required = false) String state,
                         @RequestHeader(name = "Accept", defaultValue = "") String accept,
                         HttpServletRequest request,
                         HttpServletResponse response) throws java.io.IOException {
        if (!oauth.consumeState(state)) {
            denyCallback(accept, response, "invalid_state", "Невалидный state");
            return;
        }
        if (code == null || code.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Отсутствует параметр code");
        }

        String accessToken = oauth.exchangeCodeForToken(code);
        TpuOAuthService.TpuUser user = oauth.checkToken(accessToken);
        if (!adminUsers.isAdmin(user.userId(), user.username())) {
            // user_id в redirect'е — чтобы действующий админ мог добавить этого человека
            denyCallback(accept, response, "forbidden", "Недостаточно прав для входа в админ-панель",
                    "&user_id=" + user.userId());
            return;
        }
        adminUsers.touchUsername(user.userId(), user.username());
        invalidateSession(request);

        String token = jwt.issue(new JwtService.AuthUser(user.userId(), user.username(), true));
        ResponseCookie cookie = ResponseCookie.from(COOKIE_NAME, token)
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path("/")
                .maxAge(jwt.ttlSeconds())
                .build();
        response.addHeader("Set-Cookie", cookie.toString());
        response.sendRedirect(successRedirect);
    }

    /**
     * GET /auth/me — текущий админ (401 без/с просроченной cookie).
     */
    @GetMapping("/me")
    public Map<String, Object> me(@RequestAttribute("auth.user") JwtService.AuthUser user) {
        // Map.of падает NPE на null-значениях (например, токен без клейма username)
        java.util.Map<String, Object> me = new java.util.HashMap<>();
        me.put("user_id", user.userId());
        me.put("username", user.username());
        me.put("is_admin", user.admin());
        return me;
    }

    /**
     * GET /auth/csrf — CSRF-токен, привязанный к сессии.
     */
    @GetMapping("/csrf")
    public ResponseEntity<Map<String, String>> csrf(HttpServletRequest request) {
        CsrfToken token = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        if (token == null) {
            return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Map.of("token", token.getToken(), "header_name", token.getHeaderName()));
    }

    /**
     * POST /auth/logout — сброс cookie. 204.
     */
    @PostMapping("/logout")
    public void logout(HttpServletRequest request, HttpServletResponse response) {
        invalidateSession(request);
        ResponseCookie cookie = ResponseCookie.from(COOKIE_NAME, "")
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path("/")
                .maxAge(0)
                .build();
        response.addHeader("Set-Cookie", cookie.toString());
        response.setStatus(HttpServletResponse.SC_NO_CONTENT);
    }

    private void invalidateSession(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }

    private void denyCallback(String accept, HttpServletResponse response, String reason, String message,
                              String extraQuery)
            throws java.io.IOException {
        // При навигации браузеру нужна страница входа. Для API сохраняем статус 403.
        if (org.springframework.http.MediaType.parseMediaTypes(accept).stream()
                .anyMatch(type -> "text".equals(type.getType()) && "html".equals(type.getSubtype())
                        && type.getQualityValue() > 0)) {
            response.sendRedirect("/admin/login?error=" + reason + (extraQuery != null ? extraQuery : ""));
            return;
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, message);
    }

    private void denyCallback(String accept, HttpServletResponse response, String reason, String message)
            throws java.io.IOException {
        denyCallback(accept, response, reason, message, null);
    }

    /** Текущий пользователь из cookie (используется и фильтром админ-эндпоинтов). */
    public java.util.Optional<JwtService.AuthUser> currentUser(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return java.util.Optional.empty();
        }
        for (Cookie c : cookies) {
            if (COOKIE_NAME.equals(c.getName())) {
                return jwt.verify(c.getValue());
            }
        }
        return java.util.Optional.empty();
    }
}
