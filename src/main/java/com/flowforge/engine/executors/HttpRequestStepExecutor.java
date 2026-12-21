package com.flowforge.engine.executors;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowforge.config.AppConfig;
import com.flowforge.config.FlowForgeProperties;
import com.flowforge.engine.StepContext;
import com.flowforge.engine.StepExecutionException;
import com.flowforge.engine.StepExecutor;
import com.flowforge.engine.StepResult;
import com.flowforge.enums.StepType;
import com.flowforge.exception.BadRequestException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

/**
 * HTTP_REQUEST - calls an HTTP(S) endpoint.
 * Config:
 *   {"method": "GET|POST|PUT|PATCH|DELETE", "url": "https://...", "headers": {"X-Key": "v"},
 *    "body": {...} or "text", "timeoutSeconds": 30, "expectedStatus": [200, 201]}
 * - body: an object/array is sent as JSON (Content-Type defaults to application/json), a string is sent as is.
 * - expectedStatus: optional list; by default any 2xx status is a success. Anything else fails the step.
 * - redirects are not followed; localhost/private addresses are blocked unless
 *   flowforge.execution.http.allow-private-addresses=true.
 * Output: {"statusCode", "headers", "body"} (body is parsed JSON when possible, text is truncated).
 */
@Component
@RequiredArgsConstructor
public class HttpRequestStepExecutor implements StepExecutor {

    private static final Set<String> METHODS = Set.of("GET", "POST", "PUT", "PATCH", "DELETE");

    private final FlowForgeProperties props;
    private final ObjectMapper mapper = AppConfig.plainMapper();
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    @Override
    public StepType type() {
        return StepType.HTTP_REQUEST;
    }

    @Override
    public void validate(Map<String, Object> config) {
        Object url = config.get("url");
        if (!(url instanceof String u) || u.isBlank()) {
            throw new BadRequestException("HTTP_REQUEST: 'url' is required");
        }
        if (!u.contains("{{")) { // templated URLs are validated when they run
            URI uri = parseUri(u);
            if (uri == null) {
                throw new BadRequestException("HTTP_REQUEST: 'url' must be a valid http(s) URL");
            }
        }
        String method = String.valueOf(config.getOrDefault("method", "GET")).toUpperCase();
        if (!METHODS.contains(method)) {
            throw new BadRequestException("HTTP_REQUEST: method must be one of " + METHODS);
        }
        if (config.containsKey("headers") && !(config.get("headers") instanceof Map)) {
            throw new BadRequestException("HTTP_REQUEST: 'headers' must be an object");
        }
        if (config.containsKey("timeoutSeconds")) {
            if (!(config.get("timeoutSeconds") instanceof Number n) || n.intValue() < 1 || n.intValue() > 300) {
                throw new BadRequestException("HTTP_REQUEST: timeoutSeconds must be a number between 1 and 300");
            }
        }
        if (config.containsKey("expectedStatus") && !(config.get("expectedStatus") instanceof List)) {
            throw new BadRequestException("HTTP_REQUEST: 'expectedStatus' must be a list of status codes");
        }
    }

    @Override
    public StepResult execute(StepContext ctx) throws StepExecutionException {
        Map<String, Object> c = ctx.config();
        URI uri = parseUri(String.valueOf(c.get("url")));
        if (uri == null) {
            throw new StepExecutionException("Invalid URL: " + c.get("url"));
        }
        assertAllowedHost(uri);

        String method = String.valueOf(c.getOrDefault("method", "GET")).toUpperCase();
        int timeout = c.get("timeoutSeconds") instanceof Number n ? n.intValue() : props.getExecution().getHttp().getDefaultTimeoutSeconds();

        HttpRequest.Builder builder = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(timeout));
        Object body = c.get("body");
        boolean jsonBody = body instanceof Map || body instanceof List;
        HttpRequest.BodyPublisher publisher = HttpRequest.BodyPublishers.noBody();
        try {
            if (body != null && !"".equals(body) && !method.equals("GET")) {
                publisher = HttpRequest.BodyPublishers.ofString(jsonBody ? mapper.writeValueAsString(body) : String.valueOf(body));
            }
        } catch (IOException e) {
            throw new StepExecutionException("Request body cannot be serialised: " + e.getMessage());
        }
        if (jsonBody) {
            builder.header("Content-Type", "application/json");
        }
        if (c.get("headers") instanceof Map<?, ?> headers) {
            headers.forEach((k, v) -> builder.setHeader(String.valueOf(k), String.valueOf(v)));
        }
        builder.method(method, publisher);

        HttpResponse<String> response;
        try {
            response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new StepExecutionException("HTTP request was interrupted", e);
        } catch (IOException | IllegalArgumentException e) {
            throw new StepExecutionException("HTTP request to " + uri.getHost() + " failed: " + e.getMessage(), e);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("statusCode", response.statusCode());
        Map<String, String> headers = new LinkedHashMap<>();
        response.headers().map().forEach((k, v) -> headers.put(k, String.join(", ", v)));
        out.put("headers", headers);
        out.put("body", parseBody(response.body()));

        if (!isExpected(c.get("expectedStatus"), response.statusCode())) {
            throw new StepExecutionException("Unexpected HTTP status " + response.statusCode() + " from " + method + " " + uri.getHost());
        }
        return StepResult.of(out);
    }

    private boolean isExpected(Object expected, int status) {
        if (expected instanceof List<?> list && !list.isEmpty()) {
            return list.stream().anyMatch(e -> e instanceof Number n && n.intValue() == status
                    || (e instanceof String s && s.equals(String.valueOf(status))));
        }
        return status >= 200 && status < 300;
    }

    private Object parseBody(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        String text = raw.length() > props.getExecution().getHttp().getMaxResponseChars()
                ? raw.substring(0, props.getExecution().getHttp().getMaxResponseChars()) + "...[truncated]" : raw;
        if (text.length() == raw.length()) {
            try {
                return mapper.readValue(raw, Object.class);
            } catch (IOException ignored) {
                // not JSON, return text
            }
        }
        return text;
    }

    private URI parseUri(String url) {
        try {
            URI uri = URI.create(url.trim());
            boolean http = "http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme());
            return http && uri.getHost() != null ? uri : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** SSRF protection: do not let workflows call internal services of the machine running FlowForge. */
    private void assertAllowedHost(URI uri) throws StepExecutionException {
        if (props.getExecution().getHttp().isAllowPrivateAddresses()) {
            return;
        }
        try {
            for (InetAddress a : InetAddress.getAllByName(uri.getHost())) {
                byte[] raw = a.getAddress();
                boolean uniqueLocalV6 = raw.length == 16 && (raw[0] & 0xfe) == 0xfc;
                if (a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isLinkLocalAddress() || a.isSiteLocalAddress()
                        || a.isMulticastAddress() || uniqueLocalV6) {
                    throw new StepExecutionException("Requests to private or local addresses are blocked (" + uri.getHost() + ")");
                }
            }
        } catch (java.net.UnknownHostException e) {
            throw new StepExecutionException("Unknown host: " + uri.getHost());
        }
    }
}
