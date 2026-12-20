package com.devanshelectricals.gateway.filter;

import com.devanshelectricals.common.response.ApiError;
import com.devanshelectricals.common.response.ApiResponse;
import com.devanshelectricals.gateway.config.DevanshGatewayProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * First line of defense: verifies the same JWT every downstream service
 * issues/verifies, rejecting anything invalid, expired, or (for admin-only
 * paths) lacking the ADMIN role before it ever reaches a service instance.
 * <p>
 * This is deliberately NOT the only check — every downstream service keeps
 * its own filter (shared StatelessJwtAuthenticationFilter, or User Service's
 * DB-backed one) so a service called directly, bypassing the gateway, is
 * still protected.
 * <p>
 * Does not check the Redis token blacklist (the reactive stack here would
 * need a separate Redis client wiring); a blacklisted-but-still-valid-looking
 * token is caught by the downstream service's filter instead.
 */
@Slf4j
@Component
public class JwtValidationGlobalFilter implements GlobalFilter, Ordered {

    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();
    private static final String AUTH_HEADER = "Authorization";
    private static final String TOKEN_PREFIX = "Bearer ";

    private final DevanshGatewayProperties properties;
    private final ObjectMapper objectMapper;
    private final SecretKey signingKey;

    public JwtValidationGlobalFilter(DevanshGatewayProperties properties,
                                      ObjectMapper objectMapper,
                                      @Value("${jwt.secret}") String jwtSecret) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.signingKey = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();

        // An /admin segment is never public, even if a broad public pattern like
        // /api/products/* happens to match it (e.g. POST /api/products/admin).
        boolean adminSegment = path.contains("/admin/") || path.endsWith("/admin");
        if (!adminSegment && matchesAny(path, properties.getPublicPaths())) {
            return chain.filter(exchange);
        }

        String header = exchange.getRequest().getHeaders().getFirst(AUTH_HEADER);
        if (header == null || !header.startsWith(TOKEN_PREFIX)) {
            return reject(exchange, HttpStatus.UNAUTHORIZED, "Missing or malformed Authorization header");
        }
        String token = header.substring(TOKEN_PREFIX.length());

        Claims claims;
        try {
            claims = Jwts.parser().verifyWith(signingKey).build().parseSignedClaims(token).getPayload();
        } catch (JwtException | IllegalArgumentException ex) {
            log.warn("Gateway rejected invalid JWT for {} {}: {}", exchange.getRequest().getMethod(), path, ex.getMessage());
            return reject(exchange, HttpStatus.UNAUTHORIZED, "Invalid or expired token");
        }

        String role = claims.get("role", String.class);
        if (matchesAny(path, properties.getAdminPaths()) && !"ADMIN".equals(role)) {
            log.warn("Gateway rejected non-admin access to {} {} (role={})", exchange.getRequest().getMethod(), path, role);
            return reject(exchange, HttpStatus.FORBIDDEN, "Administrator role required");
        }

        Long userId = claims.get("userId", Long.class);
        String email = claims.getSubject();

        ServerHttpRequest mutatedRequest = exchange.getRequest().mutate()
                .header("X-User-Id", userId != null ? String.valueOf(userId) : "")
                .header("X-User-Email", email != null ? email : "")
                .header("X-User-Role", role != null ? role : "")
                .build();

        return chain.filter(exchange.mutate().request(mutatedRequest).build());
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 1; // after correlation id, before routing
    }

    private boolean matchesAny(String path, List<String> patterns) {
        return patterns != null && patterns.stream().anyMatch(p -> PATH_MATCHER.match(p, path));
    }

    private Mono<Void> reject(ServerWebExchange exchange, HttpStatus status, String message) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        ApiError error = ApiError.builder()
                .statusCode(status.value())
                .errorCode(status == HttpStatus.FORBIDDEN ? "FORBIDDEN" : "UNAUTHORIZED")
                .details(message)
                .build();
        ApiResponse<Object> body = ApiResponse.error(message, error);

        try {
            byte[] bytes = objectMapper.writeValueAsBytes(body);
            DataBuffer buffer = response.bufferFactory().wrap(bytes);
            return response.writeWith(Mono.just(buffer));
        } catch (Exception e) {
            return response.setComplete();
        }
    }
}
