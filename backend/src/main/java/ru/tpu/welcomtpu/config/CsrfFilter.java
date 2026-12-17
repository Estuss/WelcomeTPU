package ru.tpu.welcomtpu.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

/**
 * CSRF protection for admin endpoints (double-submit cookie, signed token).
 * Disabled by default (security.csrf.enabled=false) until the frontend
 * is updated: it must fetch GET /api/v1/auth/csrf and send the token
 * in the X-CSRF-Token header for every mutating admin request.
 *
 * The token is a stateless HMAC of the JWT secret, so a random
 * attacker-supplied cookie/header pair is rejected by the server.
 */
@Component
@Order(3)
public class CsrfFilter extends OncePerRequestFilter {

    public static final String COOKIE_NAME = "csrf_token";
    public static final String HEADER_NAME = "X-CSRF-Token";

    @Value("${security.csrf.enabled:false}")
    private boolean enabled;
    @Value("${auth.jwt.secret}")
    private String secret;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!enabled) {
            return true;
        }
        boolean mutating = !"GET".equals(request.getMethod())
                && !"HEAD".equals(request.getMethod())
                && !"OPTIONS".equals(request.getMethod());
        return !mutating || !request.getRequestURI().startsWith("/api/v1/admin/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String token = request.getHeader(HEADER_NAME);
        boolean valid = token != null && !token.isBlank()
                && token.equals(cookieValue(request))
                && token.equals(expectedToken());
        if (!valid) {
            response.sendError(HttpStatus.FORBIDDEN.value(),
                    "CSRF-токен отсутствует или неверен (GET /api/v1/auth/csrf)");
            return;
        }
        chain.doFilter(request, response);
    }

    private static String cookieValue(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie c : cookies) {
            if (COOKIE_NAME.equals(c.getName())) {
                return c.getValue();
            }
        }
        return null;
    }

    /** Stable signed token: HMAC-SHA256(jwt secret, "csrf"). */
    public String expectedToken() {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal("csrf".getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HmacSHA256 недоступен", e);
        }
    }
}
