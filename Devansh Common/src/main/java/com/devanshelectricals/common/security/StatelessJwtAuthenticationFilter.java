package com.devanshelectricals.common.security;

import com.devanshelectricals.common.constants.AppConstants;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Single reusable stateless JWT filter for every resource service
 * (Product, Cart, Order, Payment, Shipping, Inventory ...).
 *
 * Unlike User Service (which owns users and loads them from its database),
 * resource services only trust the signed claims — no DB lookup is needed.
 *
 * Enable per service with:  devansh.security.jwt-filter.enabled=true
 * Services not setting the property are completely unaffected.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "devansh.security.jwt-filter.enabled", havingValue = "true")
public class StatelessJwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenParser tokenParser;
    private final ObjectProvider<TokenBlacklistService> blacklistProvider;

    public StatelessJwtAuthenticationFilter(JwtTokenParser tokenParser,
                                             ObjectProvider<TokenBlacklistService> blacklistProvider) {
        this.tokenParser = tokenParser;
        this.blacklistProvider = blacklistProvider;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(AppConstants.HEADER_AUTH);
        if (header == null || !header.startsWith(AppConstants.TOKEN_PREFIX)) {
            chain.doFilter(request, response);
            return;
        }
        String token = header.substring(AppConstants.TOKEN_PREFIX.length());
        try {
            TokenBlacklistService blacklist = blacklistProvider.getIfAvailable();
            if (blacklist != null && blacklist.isBlacklisted(token)) {
                log.warn("Rejected blacklisted JWT for {} {}", request.getMethod(), request.getRequestURI());
                chain.doFilter(request, response);
                return;
            }
            Claims claims = tokenParser.parse(token);
            if (SecurityContextHolder.getContext().getAuthentication() == null) {
                String email = claims.getSubject();
                String role = claims.get("role", String.class);
                if (email != null && role != null) {
                    var authentication = new UsernamePasswordAuthenticationToken(
                            email, null, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
                    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                    // userId claim exposed for controllers/services that need the caller's id
                    request.setAttribute("userId", claims.get("userId", Long.class));
                }
            }
        } catch (Exception ex) {
            // Never disclose parsing details to the client; Spring Security will
            // return 401/403 for protected routes when no authentication is set.
            log.warn("Rejected invalid JWT for {} {}", request.getMethod(), request.getRequestURI());
        }
        chain.doFilter(request, response);
    }
}
