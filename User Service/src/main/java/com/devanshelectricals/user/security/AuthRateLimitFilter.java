package com.devanshelectricals.user.security;

import com.devanshelectricals.common.constants.AppConstants;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.Set;

/**
 * Fixed-window rate limit on credential-guessing and email-spamming
 * endpoints, counted per client IP in Redis (INCR + TTL), so the limit holds
 * across every User Service instance. Fails open if Redis is unreachable —
 * an outage of the rate limiter must not take login down with it.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final Set<String> LIMITED = Set.of(
            "/api/auth/login",
            "/api/auth/register",
            "/api/auth/forgot-password",
            "/api/auth/reset-password",
            "/api/auth/resend-verification");

    private final StringRedisTemplate redis;
    private final int maxRequests;
    private final Duration window;

    public AuthRateLimitFilter(StringRedisTemplate redis,
                               @Value("${auth.rate-limit.max-requests:10}") int maxRequests,
                               @Value("${auth.rate-limit.window-seconds:60}") long windowSeconds) {
        this.redis = redis;
        this.maxRequests = maxRequests;
        this.window = Duration.ofSeconds(windowSeconds);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equalsIgnoreCase(request.getMethod()) || !LIMITED.contains(request.getServletPath());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String key = AppConstants.REDIS_RATE_LIMIT_PREFIX + "auth:" + request.getServletPath() + ":" + clientIp(request);
        try {
            Long count = redis.opsForValue().increment(key);
            if (count != null && count == 1L) {
                redis.expire(key, window);
            }
            if (count != null && count > maxRequests) {
                log.warn("Rate limit exceeded for {} from {}", request.getServletPath(), clientIp(request));
                response.setStatus(429);
                response.setContentType("application/json");
                response.setHeader("Retry-After", String.valueOf(window.toSeconds()));
                response.getWriter().write("{\"success\":false,\"message\":\"Too many requests\",\"error\":{\"statusCode\":429,"
                        + "\"errorCode\":\"RATE_LIMITED\",\"details\":\"Too many attempts. Please wait a minute and try again.\"}}");
                return;
            }
        } catch (Exception ex) {
            log.warn("Rate limiter unavailable (Redis), allowing request: {}", ex.getMessage());
        }
        chain.doFilter(request, response);
    }

    /** Behind the gateway the real client is the first X-Forwarded-For entry. */
    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
