package com.skybook.shared.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.MDC;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

@Component
public class IdempotencyFilter extends OncePerRequestFilter {

    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
    public static final String IDEMPOTENCY_REPLAYED_HEADER = "Idempotency-Replayed";
    private static final int MAX_KEY_LENGTH = 128;

    private final Map<String, IdempotencyEntry> store = new ConcurrentHashMap<>();

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String method = request.getMethod();
        String uri = request.getRequestURI();
        boolean mutating = HttpMethod.POST.matches(method) || HttpMethod.PUT.matches(method);
        if (!mutating) {
            return true;
        }
        return uri != null && uri.startsWith("/api/v1/payments");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String key = request.getHeader(IDEMPOTENCY_KEY_HEADER);
        if (key == null || key.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }

        if (key.length() > MAX_KEY_LENGTH) {
            writeError(
                    response,
                    HttpStatus.BAD_REQUEST,
                    "INVALID_IDEMPOTENCY_KEY",
                    "Idempotency-Key header must not exceed 128 characters",
                    request.getRequestURI()
            );
            return;
        }

        CachedBodyHttpServletRequest cachedRequest = new CachedBodyHttpServletRequest(request);
        String payloadHash = sha256Hex(cachedRequest.cachedBody());
        String scopedKey = resolvePrincipalKey() + ":" + request.getMethod() + ":" + request.getRequestURI() + ":" + key;

        IdempotencyEntry existing = store.putIfAbsent(scopedKey, IdempotencyEntry.inFlightEntry(payloadHash));
        if (existing != null) {
            if (existing.inFlight()) {
                writeError(
                        response,
                        HttpStatus.CONFLICT,
                        "IDEMPOTENCY_IN_PROGRESS",
                        "A request with this Idempotency-Key is currently being processed",
                        request.getRequestURI()
                );
                return;
            }
            if (!existing.payloadHash().equals(payloadHash)) {
                writeError(
                        response,
                        HttpStatus.UNPROCESSABLE_CONTENT,
                        "IDEMPOTENCY_PAYLOAD_MISMATCH",
                        "Request payload does not match the original request for this Idempotency-Key",
                        request.getRequestURI()
                );
                return;
            }

            response.setStatus(existing.status());
            if (existing.contentType() != null) {
                response.setContentType(existing.contentType());
            }
            response.setHeader(IDEMPOTENCY_KEY_HEADER, key);
            response.setHeader(IDEMPOTENCY_REPLAYED_HEADER, "true");
            if (existing.body() != null && existing.body().length > 0) {
                response.getOutputStream().write(existing.body());
            }
            return;
        }

        ContentCachingResponseWrapper wrappedResponse = new ContentCachingResponseWrapper(response);
        try {
            filterChain.doFilter(cachedRequest, wrappedResponse);
        } catch (IOException | ServletException | RuntimeException | Error ex) {
            store.remove(scopedKey);
            throw ex;
        }

        int status = wrappedResponse.getStatus();
        if (status >= 500) {
            store.remove(scopedKey);
            wrappedResponse.copyBodyToResponse();
            return;
        }

        byte[] body = wrappedResponse.getContentAsByteArray();
        store.put(scopedKey, new IdempotencyEntry(
                false,
                payloadHash,
                status,
                wrappedResponse.getContentType(),
                body
        ));
        wrappedResponse.setHeader(IDEMPOTENCY_KEY_HEADER, key);
        wrappedResponse.setHeader(IDEMPOTENCY_REPLAYED_HEADER, "false");
        wrappedResponse.copyBodyToResponse();
    }

    private String resolvePrincipalKey() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthenticatedUser user) {
            return user.userId().toString();
        }
        return "anonymous";
    }

    private void writeError(
            HttpServletResponse response,
            HttpStatus status,
            String code,
            String message,
            String path
    ) throws IOException {
        String traceId = MDC.get(TraceCorrelationFilter.MDC_TRACE_ID);
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(
                "{\"timestamp\":\"" + Instant.now()
                        + "\",\"status\":" + status.value()
                        + ",\"code\":\"" + code + "\""
                        + ",\"message\":\"" + message + "\""
                        + ",\"path\":\"" + (path == null ? "" : path) + "\""
                        + ",\"traceId\":\"" + (traceId == null ? "" : traceId) + "\"}"
        );
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private record IdempotencyEntry(
            boolean inFlight,
            String payloadHash,
            int status,
            String contentType,
            byte[] body
    ) {
        static IdempotencyEntry inFlightEntry(String payloadHash) {
            return new IdempotencyEntry(true, payloadHash, 0, null, null);
        }
    }

    private static final class CachedBodyHttpServletRequest extends HttpServletRequestWrapper {

        private final byte[] cachedBody;

        private CachedBodyHttpServletRequest(HttpServletRequest request) throws IOException {
            super(request);
            this.cachedBody = request.getInputStream().readAllBytes();
        }

        byte[] cachedBody() {
            return cachedBody;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream bais = new ByteArrayInputStream(cachedBody);
            return new ServletInputStream() {
                @Override
                public boolean isFinished() {
                    return bais.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener readListener) {
                }

                @Override
                public int read() {
                    return bais.read();
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }
    }
}
