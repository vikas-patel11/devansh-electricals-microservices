package com.devanshelectricals.common.security;

import com.devanshelectricals.common.constants.AppConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;

/**
 * Access-token blacklist, shared by every service that enables the JWT filter.
 * <p>
 * Revoked tokens are recorded by the SHA-256 hash of the raw JWT (never the token
 * itself) with a Redis TTL equal to the token's remaining lifetime — once the TTL
 * expires the token would have been rejected as expired anyway, so the key can be
 * dropped. {@link StatelessJwtAuthenticationFilter} (and User Service's own filter)
 * check {@link #isBlacklisted(String)} before trusting a token's claims.
 * <p>
 * Registered in any service that has spring-boot-starter-data-redis on its
 * classpath (gated purely on {@code @ConditionalOnClass}, independent of the
 * jwt-filter property) — this lets User Service (the issuer) and every resource
 * service (the verifiers) share one blacklist through the same Redis instance.
 * If the starter is present but no connection ever comes up (e.g. Redis down at
 * startup), calls fail open — logged, not thrown — so an unreachable Redis
 * degrades logout revocation rather than breaking auth for every request.
 */
@Slf4j
@Component
@ConditionalOnClass(RedisConnectionFactory.class)
public class TokenBlacklistService {

    private static final String KEY_PREFIX = AppConstants.REDIS_TOKEN_BLACKLIST;

    @Autowired(required = false)
    private StringRedisTemplate redisTemplate;

    /** Marks a token revoked until it would have expired anyway. */
    public void blacklist(String rawToken, Duration remainingTtl) {
        if (redisTemplate == null) {
            log.warn("Token blacklist requested but Redis is not available — token remains valid until natural expiry");
            return;
        }
        if (remainingTtl.isNegative() || remainingTtl.isZero()) {
            return; // already expired naturally, nothing to do
        }
        try {
            redisTemplate.opsForValue().set(KEY_PREFIX + hash(rawToken), "revoked", remainingTtl);
        } catch (Exception ex) {
            log.warn("Could not write token blacklist entry to Redis: {}", ex.getMessage());
        }
    }

    /** True if this exact token was explicitly revoked (e.g. via logout). */
    public boolean isBlacklisted(String rawToken) {
        if (redisTemplate == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(KEY_PREFIX + hash(rawToken)));
        } catch (Exception ex) {
            log.warn("Could not read token blacklist from Redis, failing open for this check: {}", ex.getMessage());
            return false;
        }
    }

    private String hash(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 is always available on the JVM; this branch is unreachable in practice.
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
