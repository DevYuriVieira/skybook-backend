package com.skybook.shared.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final long WINDOW_SECONDS = 60L;

    private static final DefaultRedisScript<Long> INCREMENT_WITH_TTL = new DefaultRedisScript<>(
            """
            local count = redis.call('incr', KEYS[1])
            if count == 1 then
              redis.call('expire', KEYS[1], tonumber(ARGV[1]))
            end
            return count
            """,
            Long.class
    );

    private final StringRedisTemplate redisTemplate;
    private final Map<String, LocalWindow> localBuckets = new ConcurrentHashMap<>();

    public RateLimitFilter() {
        this((StringRedisTemplate) null);
    }

    @Autowired
    public RateLimitFilter(Optional<StringRedisTemplate> redisTemplate) {
        this(redisTemplate.orElse(null));
    }

    public RateLimitFilter(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        RateRule rule = matchRule(request.getMethod(), request.getRequestURI());
        if (rule == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientKey = resolveClientIp(request);
        String bucketKey = "skybook:ratelimit:" + rule.bucket() + ":" + clientKey;
        long currentCount = incrementCounter(bucketKey);
        long remaining = Math.max(0L, rule.limitPerMinute() - currentCount);

        response.setHeader("X-RateLimit-Limit", String.valueOf(rule.limitPerMinute()));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(remaining));

        if (currentCount > rule.limitPerMinute()) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader("Retry-After", String.valueOf(WINDOW_SECONDS));
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            String traceId = MDC.get(TraceCorrelationFilter.MDC_TRACE_ID);
            response.getWriter().write(
                    "{\"timestamp\":\"" + Instant.now()
                            + "\",\"status\":429,\"code\":\"RATE_LIMIT_EXCEEDED\","
                            + "\"message\":\"Too many requests. Please wait before trying again.\","
                            + "\"path\":\"" + request.getRequestURI() + "\","
                            + "\"traceId\":\"" + (traceId == null ? "" : traceId) + "\"}"
            );
            return;
        }

        filterChain.doFilter(request, response);
    }

    private long incrementCounter(String key) {
        if (redisTemplate != null) {
            try {
                Long count = redisTemplate.execute(INCREMENT_WITH_TTL, List.of(key), String.valueOf(WINDOW_SECONDS));
                if (count != null) {
                    return count;
                }
            } catch (RuntimeException ignored) {
                // Fall back to process-local counter when Redis is unavailable
            }
        }
        long nowEpochSec = Instant.now().getEpochSecond();
        LocalWindow window = localBuckets.compute(key, (k, existing) -> {
            if (existing == null || nowEpochSec - existing.windowStartSec >= WINDOW_SECONDS) {
                return new LocalWindow(nowEpochSec, new AtomicInteger(1));
            }
            existing.counter.incrementAndGet();
            return existing;
        });
        return window.counter.get();
    }

    private RateRule matchRule(String method, String uri) {
        if (!HttpMethod.POST.matches(method)) {
            return null;
        }
        if ("/api/v1/auth/login".equals(uri)) {
            return new RateRule("auth-login", 10);
        }
        if ("/api/v1/auth/register".equals(uri)) {
            return new RateRule("auth-register", 6);
        }
        if (uri.startsWith("/api/v1/flights/") && uri.endsWith("/seats/hold")) {
            return new RateRule("seat-hold", 20);
        }
        return null;
    }

    String resolveClientIp(HttpServletRequest request) {
        String directIp = request.getRemoteAddr();
        if (!isTrustedProxy(directIp)) {
            return directIp == null ? "unknown" : directIp;
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            String[] hops = forwarded.split(",");
            for (int i = hops.length - 1; i >= 0; i -= 1) {
                String candidate = hops[i].trim();
                if (!candidate.isEmpty() && !isTrustedProxy(candidate)) {
                    return candidate;
                }
            }
            String first = hops[0].trim();
            if (!first.isEmpty()) {
                return first;
            }
        }
        return directIp;
    }

    boolean isTrustedProxy(String ip) {
        if (ip == null || ip.isBlank()) {
            return false;
        }
        String trimmed = ip.trim();
        if ("127.0.0.1".equals(trimmed)
                || "::1".equals(trimmed)
                || "0:0:0:0:0:0:0:1".equals(trimmed)) {
            return true;
        }
        String[] octets = trimmed.split("\\.");
        if (octets.length != 4) {
            return false;
        }
        try {
            int first = Integer.parseInt(octets[0]);
            int second = Integer.parseInt(octets[1]);
            int third = Integer.parseInt(octets[2]);
            int fourth = Integer.parseInt(octets[3]);
            if (first < 0 || first > 255 || second < 0 || second > 255
                    || third < 0 || third > 255 || fourth < 0 || fourth > 255) {
                return false;
            }
            if (first == 10 || first == 127) {
                return true;
            }
            if (first == 192 && second == 168) {
                return true;
            }
            return first == 172 && second >= 16 && second <= 31;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private record RateRule(String bucket, int limitPerMinute) {
    }

    private record LocalWindow(long windowStartSec, AtomicInteger counter) {
    }
}
