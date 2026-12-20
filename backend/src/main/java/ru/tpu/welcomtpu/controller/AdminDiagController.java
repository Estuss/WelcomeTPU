package ru.tpu.welcomtpu.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.File;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;

/**
 * Временный диагностический эндпоинт для отладки OAuth ТПУ на проде.
 *
 * Доступ только через /api/v1/admin/** (AdminAuthFilter), т.е. нужен валидный
 * админ-JWT. Ничего из секретов не возвращает: ни client_secret, ни содержимое
 * secret-файлов. Используется, чтобы понять, где именно зависает исходящий
 * вызов oauth.tpu.ru: DNS / TCP / TLS / HTTP.
 */
@RestController
@RequestMapping("/api/v1/admin/diag")
public class AdminDiagController {

    @Value("${oauth.tpu.authorize-url:https://oauth.tpu.ru/authorize}")
    private String authorizeUrl;

    @Value("${oauth.tpu.access-token-url:https://oauth.tpu.ru/access_token}")
    private String accessTokenUrl;

    @Value("${oauth.tpu.check-token-url:https://oauth.tpu.ru/check-token}")
    private String checkTokenUrl;

    @Value("${oauth.tpu.client-id}")
    private String clientId;

    @Value("${oauth.tpu.client-secret}")
    private String clientSecret;

    @Value("${oauth.tpu.redirect-uri}")
    private String redirectUri;

    /** Хост и порт, на который бэкенд реально ходит за токеном. */
    private static final String DIAG_HOST = "oauth.tpu.ru";
    private static final int DIAG_PORT = 443;
    private static final Duration DIAG_TIMEOUT = Duration.ofSeconds(5);

    /**
     * Прогоняет по шагам всю сетевую часть OAuth: DNS, TCP, HTTPS-запросы
     * к authorize/check-token/access_token с фейковым кодом.
     * Возвращает подробный отчёт с таймингами и ошибками.
     */
    @GetMapping("/oauth")
    public Map<String, Object> oauth() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("config", config());
        out.put("env", proxyEnv());
        out.put("dns", runWithTimeout(this::dnsProbe));
        out.put("resolvConf", safeReadFile("/etc/resolv.conf", 4000));
        out.put("hosts", safeReadFile("/etc/hosts", 4000));
        out.put("tcp", runWithTimeout(this::tcpProbe));
        out.put("authorize", runWithTimeout(() -> httpGet(authorizeUrl)));
        out.put("checkToken", runWithTimeout(() -> httpGet(checkTokenUrl)));
        out.put("accessTokenFakeCode", runWithTimeout(this::accessTokenFakeCode));
        out.put("outboundControl", runWithTimeout(this::outboundControlProbe));
        out.put("outboundIp", runWithTimeout(() -> httpGet("https://api.ipify.org")));
        return out;
    }

    // ------------------------------------------------------------------

    private Map<String, Object> config() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("authorizeUrl", authorizeUrl);
        m.put("accessTokenUrl", accessTokenUrl);
        m.put("checkTokenUrl", checkTokenUrl);
        m.put("redirectUri", redirectUri);
        m.put("clientId", clientId);
        m.put("clientSecretPresent", clientSecret != null && !clientSecret.isBlank());
        m.put("javaVersion", System.getProperty("java.version"));
        return m;
    }

    /** Только сетевые/прокси-переменные, секретные переменные не читаем. */
    private Map<String, Object> proxyEnv() {
        List<String> keys = List.of(
                "HTTP_PROXY", "HTTPS_PROXY", "NO_PROXY",
                "http_proxy", "https_proxy", "no_proxy",
                "JAVA_TOOL_OPTIONS", "JDK_JAVA_OPTIONS",
                "https.proxyHost", "https.proxyPort",
                "http.proxyHost", "http.proxyPort",
                "java.net.useSystemProxies"
        );
        Map<String, Object> m = new LinkedHashMap<>();
        for (String key : keys) {
            String value = System.getenv(key);
            if (value == null) {
                value = System.getProperty(key);
            }
            m.put(key, value);
        }
        return m;
    }

    private Map<String, Object> dnsProbe() throws Exception {
        long start = System.nanoTime();
        InetAddress[] addresses = InetAddress.getAllByName(DIAG_HOST);
        List<String> ips = new ArrayList<>();
        for (InetAddress a : addresses) {
            ips.add(a.getHostAddress());
        }
        return success("addresses", ips, elapsedMs(start));
    }

    private Map<String, Object> tcpProbe() throws Exception {
        long start = System.nanoTime();
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(DIAG_HOST, DIAG_PORT), (int) DIAG_TIMEOUT.toMillis());
            Map<String, Object> result = success("connected", true, elapsedMs(start));
            result.put("remoteAddress", String.valueOf(socket.getRemoteSocketAddress()));
            return result;
        }
    }

    /** Контрольный внешний хост: отличает «заблокирован только ТПУ» от «весь исходящий трафик». */
    private Map<String, Object> outboundControlProbe() throws Exception {
        long start = System.nanoTime();
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("api.ipify.org", 443), (int) DIAG_TIMEOUT.toMillis());
            Map<String, Object> result = success("connected", true, elapsedMs(start));
            result.put("remoteAddress", String.valueOf(socket.getRemoteSocketAddress()));
            return result;
        }
    }

    /** Обычный GET без параметров: проверяет, отвечает ли oauth.tpu.ru вообще. */
    private Map<String, Object> httpGet(String url) throws Exception {
        long start = System.nanoTime();
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(DIAG_TIMEOUT)
                .build();
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(DIAG_TIMEOUT)
                .GET()
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        Map<String, Object> result = success("status", response.statusCode(), elapsedMs(start));
        result.put("body", truncate(response.body()));
        return result;
    }

    /**
     * Тот же запрос, который делает реальный callback, но с заведомо фейковым code.
     * Нужен, чтобы понять, отвечает ли oauth.tpu.ru на запрос с нашими кредами.
     * В ответ попадает только статус и тело ответа, URL/секрет не возвращаются.
     */
    private Map<String, Object> accessTokenFakeCode() throws Exception {
        String fakeCode = "diag-fake-code-" + System.currentTimeMillis();
        String url = accessTokenUrl
                + "?client_id=" + urlEncode(clientId)
                + "&client_secret=" + urlEncode(clientSecret)
                + "&redirect_uri=" + urlEncode(redirectUri)
                + "&code=" + urlEncode(fakeCode)
                + "&grant_type=authorization_code";
        return httpGet(url);
    }

    // ------------------------------------------------------------------

    private static Map<String, Object> success(String key, Object value, long elapsedMs) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(key, value);
        m.put("elapsedMs", elapsedMs);
        m.put("error", null);
        return m;
    }

    private static Map<String, Object> error(String message, long elapsedMs) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("elapsedMs", elapsedMs);
        m.put("error", message);
        return m;
    }

    /**
     * Гоняет probe в отдельном потоке с жёстким таймаутом, чтобы даже
     * зависший DNS/TCP не превратил эндпоинт в ещё один вечный 504.
     */
    private Map<String, Object> runWithTimeout(Callable<Map<String, Object>> probe) {
        long start = System.nanoTime();
        try {
            return CompletableFuture.supplyAsync(() -> {
                try {
                    return probe.call();
                } catch (Exception e) {
                    throw new CompletionException(e);
                }
            }).orTimeout(DIAG_TIMEOUT.toSeconds(), TimeUnit.SECONDS).join();
        } catch (CompletionException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            return error(cause.getClass().getSimpleName() + ": " + String.valueOf(cause.getMessage()),
                    elapsedMs(start));
        } catch (Exception e) {
            return error(e.getClass().getSimpleName() + ": " + String.valueOf(e.getMessage()),
                    elapsedMs(start));
        }
    }

    private static long elapsedMs(long startNano) {
        return (System.nanoTime() - startNano) / 1_000_000;
    }

    private static String urlEncode(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    /** Короткое тело ответа, чтобы не тащить лишнее в ответ и логи. */
    private static String truncate(String s) {
        if (s == null) {
            return null;
        }
        return s.length() <= 500 ? s : s.substring(0, 500) + "…";
    }

    /** Файлы /etc/resolv.conf и /etc/hosts нужны для диагностики DNS. */
    private static String safeReadFile(String path, int maxChars) {
        try {
            File file = new File(path);
            if (!file.exists()) {
                return null;
            }
            String content = Files.readString(file.toPath(), StandardCharsets.UTF_8);
            return content.length() <= maxChars ? content : content.substring(0, maxChars) + "…";
        } catch (Exception e) {
            return "<read failed: " + e.getClass().getSimpleName() + ">";
        }
    }
}
