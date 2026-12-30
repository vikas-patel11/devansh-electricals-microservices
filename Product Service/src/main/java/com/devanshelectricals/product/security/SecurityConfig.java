package com.devanshelectricals.product.security;

import com.devanshelectricals.common.security.StatelessJwtAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Product Service security: public catalog browsing, ADMIN-only management.
 * JWT validation is delegated to the shared StatelessJwtAuthenticationFilter
 * from Devansh Common (enabled via devansh.security.jwt-filter.enabled=true),
 * so no JWT parsing code is duplicated in this service.
 */
@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {
    private final StatelessJwtAuthenticationFilter jwtAuthenticationFilter;

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**", "/actuator/health/**").permitAll()
                        // Catalog structure (categories, brands) is admin-only;
                        // SELLER may manage products and variants within it.
                        .requestMatchers("/api/products/admin/categories/**", "/api/products/admin/brands/**").hasRole("ADMIN")
                        .requestMatchers("/api/products/admin/**").hasAnyRole("ADMIN", "SELLER")
                        .requestMatchers("/api/products/**").permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
