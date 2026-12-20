package com.devanshelectricals.user.security;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.common.security.TokenBlacklistService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * User Service keeps its OWN filter (not the shared one from Devansh Common)
 * on purpose: as the token issuer it loads the real user from its database,
 * so disabled/deleted accounts are rejected even with a still-valid token.
 * Resource services use the shared StatelessJwtAuthenticationFilter instead.
 */
@Slf4j
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final UserDetailsService userDetailsService;
    private final ObjectProvider<TokenBlacklistService> blacklistProvider;

    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();

    public JwtAuthenticationFilter(JwtUtil jwtUtil,
                                    UserDetailsService userDetailsService,
                                    ObjectProvider<TokenBlacklistService> blacklistProvider) {
        this.jwtUtil = jwtUtil;
        this.userDetailsService = userDetailsService;
        this.blacklistProvider = blacklistProvider;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return PATH_MATCHER.match("/api/auth/**", path);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        final String authHeader = request.getHeader(AppConstants.HEADER_AUTH);

        if (authHeader == null || !authHeader.startsWith(AppConstants.TOKEN_PREFIX)) {
            filterChain.doFilter(request, response);
            return;
        }

        final String token = authHeader.substring(AppConstants.TOKEN_PREFIX.length());

        try {
            TokenBlacklistService blacklist = blacklistProvider.getIfAvailable();
            if (blacklist != null && blacklist.isBlacklisted(token)) {
                log.warn("Rejected blacklisted JWT for {} {}", request.getMethod(), request.getRequestURI());
                filterChain.doFilter(request, response);
                return;
            }
            if (jwtUtil.isTokenValid(token) && SecurityContextHolder.getContext().getAuthentication() == null) {
                String email = jwtUtil.extractEmail(token);
                UserDetails userDetails = userDetailsService.loadUserByUsername(email);

                // Re-checked on every request against the DB-loaded UserDetails (not the
                // token's claims) — a still-valid token issued before the account was
                // disabled, or before an admin locked it, must stop working immediately.
                if (!userDetails.isEnabled() || !userDetails.isAccountNonLocked()) {
                    log.warn("Rejected JWT for disabled/locked account: {} {}", request.getMethod(), request.getRequestURI());
                    filterChain.doFilter(request, response);
                    return;
                }

                UsernamePasswordAuthenticationToken authToken =
                        new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
                authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authToken);
            }
        } catch (Exception e) {
            // Invalid token — do not set authentication; Spring Security returns
            // 401/403 for protected routes. Log for observability, never the token.
            log.warn("Rejected invalid JWT for {} {}", request.getMethod(), request.getRequestURI());
        }

        filterChain.doFilter(request, response);
    }
}
