package ru.tpu.welcomtpu.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Per-IP fixed-window rate limit for public endpoints.
 * Admin endpoints (/api/v1/admin/**) and static assets are not limited.
 * 429 with Retry-After when the limit is exceeded.
 */
@Component
@Order(1)
@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {

    private static final int MAX_BUCKETS = 10_000; // cleanup threshold

    @Value("${security.rate-limit.enabled:true}")
    private boolean enabled;
    @Value("${security.rate-limit.requests-per-minute:120}")
    private int requestsPerMinute;
    /** Строгий лимит для LLM-эндпоинтов (дорогой вызов модели). */
    @Value("${security.rate-limit.assistant-per-minute:10}")
    private int assistantPerMinute;

    /** ip -> counter with window start (epoch minute). */
    private final ConcurrentHashMap<String, Window> buckets = new ConcurrentHashMap<>();
    /** Отдельное окно для /api/v1/assistant/**. */
    private final ConcurrentHashMap<String, Window> assistantBuckets = new ConcurrentHashMap<>();

    private record Window(long minute, AtomicInteger count) {}

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!enabled) {
            return true;
        }
        String path = request.getRequestURI();
        boolean publicApi = (path.startsWith("/api/v1/") && !path.startsWith("/api/v1/admin/"))
                || path.startsWith("/api/system/");
        return !publicApi;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        long minute = System.currentTimeMillis() / 60_000;
        boolean assistant = request.getRequestURI().startsWith("/api/v1/assistant");
        var store = assistant ? assistantBuckets : buckets;
        int limit = assistant ? assistantPerMinute : requestsPerMinute;
        Window window = store.compute(clientIp(request), (ip, w) ->
                w == null || w.minute() != minute ? new Window(minute, new AtomicInteger()) : w);
        if (window.count().incrementAndGet() > limit) {
            response.setHeader(HttpHeaders.RETRY_AFTER, "60");
            response.sendError(429, "Слишком много запросов, попробуйте позже");
            return;
        }
        cleanup(minute);
        chain.doFilter(request, response);
    }

    /** Drop stale windows when the map grows too large. */
    private void cleanup(long currentMinute) {
        if (buckets.size() > MAX_BUCKETS) {
            buckets.values().removeIf(w -> w.minute() != currentMinute);
        }
    }

    /** Behind nginx use X-Forwarded-For (first hop), otherwise remote address. */
    private static String clientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
