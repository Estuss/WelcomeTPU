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

import java.io.IOException;
import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * Double-submit cookie CSRF protection for admin endpoints.
 * Disabled by default (security.csrf.enabled=false) until the frontend
 * is updated: it must fetch GET /api/v1/auth/csrf and send the token
 * in the X-CSRF-Token header for every mutating admin request.
 */
@Component
@Order(3)
public class CsrfFilter extends OncePerRequestFilter {

    public static final String COOKIE_NAME = "csrf_token";
    public static final String HEADER_NAME = "X-CSRF-Token";

    private static final SecureRandom RANDOM = new SecureRandom();

    @Value("${security.csrf.enabled:false}")
    private boolean enabled;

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
        String cookieToken = cookieValue(request);
        String headerToken = request.getHeader(HEADER_NAME);
        if (cookieToken == null || cookieToken.isBlank()
                || !cookieToken.equals(headerToken)) {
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

    /** New random token for GET /api/v1/auth/csrf. */
    public static String newToken() {
        return HexFormat.of().formatHex(RANDOM.generateSeed(16));
    }
}
