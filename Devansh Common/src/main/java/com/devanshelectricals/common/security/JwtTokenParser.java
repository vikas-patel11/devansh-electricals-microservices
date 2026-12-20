package com.devanshelectricals.common.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

/**
 * Shared JWT parsing/verification for all downstream resource services.
 * Tokens are issued by User Service; every other service only verifies the
 * signature and reads the claims. The secret must match the issuer's secret
 * (override via JWT_SECRET in deployed environments).
 */
@Component
@ConditionalOnProperty(name = "devansh.security.jwt-filter.enabled", havingValue = "true")
public class JwtTokenParser {

    @Value("${jwt.secret}")
    private String jwtSecret;

    /** Parses and verifies the token; throws JwtException for invalid/expired tokens. */
    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(signingKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private SecretKey signingKey() {
        return Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
    }
}
