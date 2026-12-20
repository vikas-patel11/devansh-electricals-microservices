package com.devanshelectricals.user.controller;

import com.devanshelectricals.common.exception.ResourceNotFoundException;
import com.devanshelectricals.common.exception.UnauthorizedException;
import com.devanshelectricals.common.response.ApiResponse;
import com.devanshelectricals.user.entity.User;
import com.devanshelectricals.user.repository.UserRepository;
import io.swagger.v3.oas.annotations.Hidden;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

/**
 * Service-to-service only. Not exposed through the API Gateway (no gateway
 * route matches {@code /internal/**}), and additionally gated by a shared
 * {@code X-Internal-Api-Key} so that reaching this instance directly on the
 * network is not enough on its own. Used by Notification Service to resolve
 * a customer's current email/mobile from the userId carried in events —
 * events deliberately don't carry contact details, which could go stale.
 */
@Hidden
@RestController
@RequestMapping("/internal/users")
@RequiredArgsConstructor
public class InternalUserController {

    private final UserRepository userRepository;

    @Value("${internal.api-key}")
    private String internalApiKey;

    @GetMapping("/{id}/contact")
    public ApiResponse<Map<String, Object>> contact(@PathVariable Long id,
                                                    @RequestHeader(value = "X-Internal-Api-Key", required = false) String apiKey) {
        if (apiKey == null || !MessageDigest.isEqual(apiKey.getBytes(StandardCharsets.UTF_8),
                internalApiKey.getBytes(StandardCharsets.UTF_8))) {
            throw new UnauthorizedException("Invalid internal API key");
        }
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));
        return ApiResponse.success("Contact fetched", Map.of(
                "id", user.getId(),
                "email", user.getEmail(),
                "mobile", user.getMobile(),
                "firstName", user.getFirstName() != null ? user.getFirstName() : ""));
    }
}
