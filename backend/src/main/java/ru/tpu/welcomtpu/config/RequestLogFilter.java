package ru.tpu.welcomtpu.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import ru.tpu.welcomtpu.auth.JwtService;

import java.io.IOException;
import java.util.UUID;

/**
 * Access log: one line per request (method, path, status, duration, ip, user).
 * requestId is put into MDC and included in log lines (plain and JSON formats).
 */
@Component
@Order(0)
@RequiredArgsConstructor
public class RequestLogFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RequestLogFilter.class);

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // static images are high-volume and low-value in the log
        return request.getRequestURI().startsWith("/assets/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        long start = System.currentTimeMillis();
        MDC.put("requestId", UUID.randomUUID().toString().substring(0, 8));
        try {
            chain.doFilter(request, response);
        } finally {
            long ms = System.currentTimeMillis() - start;
            int status = response.getStatus();
            Object attr = request.getAttribute("auth.user");
            String user = attr instanceof JwtService.AuthUser u ? u.username() : "-";
            String line = "{} {} -> {} {}ms ip={} user={}";
            if (status >= 500) {
                log.error(line, request.getMethod(), request.getRequestURI(), status, ms, clientIp(request), user);
            } else if (status >= 400) {
                log.warn(line, request.getMethod(), request.getRequestURI(), status, ms, clientIp(request), user);
            } else {
                log.info(line, request.getMethod(), request.getRequestURI(), status, ms, clientIp(request), user);
            }
            MDC.remove("requestId");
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
