package com.devanshelectricals.inventory.security;

import com.devanshelectricals.common.security.StatelessJwtAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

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
                        // Sales reports and cancelling a bill are for the shop owner only.
                        .requestMatchers("/api/inventory/admin/reports/**").hasRole("ADMIN")
                        .requestMatchers("/api/inventory/admin/daily-cash/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/inventory/admin/offline-sales/*/void").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/inventory/admin/shop-settings").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/inventory/admin/suppliers/*/payments").hasRole("ADMIN")
                        .requestMatchers("/api/inventory/admin/accounts/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/inventory/admin/challans/*/cancel").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/inventory/admin/customers/*", "/api/inventory/admin/suppliers/*").hasRole("ADMIN")
                        // Sellers manage stock for the goods they sell, alongside admins
                        // (stock, counter billing, purchases).
                        .requestMatchers("/api/inventory/admin/**").hasAnyRole("ADMIN", "SELLER")
                        .requestMatchers("/api/inventory/**").permitAll() // variant stock lookup is called service-to-service
                        .anyRequest().authenticated())
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
