package com.devanshelectricals.user.service.impl;

import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.common.exception.ConflictException;
import com.devanshelectricals.common.exception.ResourceNotFoundException;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.user.dto.request.ChangePasswordRequest;
import com.devanshelectricals.user.dto.request.UpdateProfileRequest;
import com.devanshelectricals.user.dto.response.AdminUserResponse;
import com.devanshelectricals.user.dto.response.UserProfileResponse;
import com.devanshelectricals.user.entity.User;
import com.devanshelectricals.user.repository.RefreshTokenRepository;
import com.devanshelectricals.user.repository.UserRepository;
import com.devanshelectricals.user.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;

    // ─── Get Profile ─────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    @Override
    public UserProfileResponse getUserProfile(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));
        return mapToProfileResponse(user);
    }

    // ─── Update Profile ───────────────────────────────────────────────────────────

    @Override
    public UserProfileResponse updateProfile(String email, UpdateProfileRequest request) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

        // If mobile is changing, check it's not taken by another user
        if (request.getMobile() != null && !request.getMobile().equals(user.getMobile())) {
            if (userRepository.existsByMobile(request.getMobile())) {
                throw new ConflictException("Mobile number already in use: " + request.getMobile());
            }
            user.setMobile(request.getMobile());
        }

        user.setFirstName(request.getFirstName());
        user.setLastName(request.getLastName());
        userRepository.save(user);

        log.info("Profile updated for user: {}", email);
        return mapToProfileResponse(user);
    }

    // ─── Change Password ──────────────────────────────────────────────────────────

    @Override
    public void changePassword(String email, ChangePasswordRequest request) {
        // 1. New & confirm must match
        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("New password and confirm password do not match");
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

        // 2. Current password must be correct
        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
            throw new BadRequestException("Current password is incorrect");
        }

        // 3. New password must be different from old
        if (passwordEncoder.matches(request.getNewPassword(), user.getPassword())) {
            throw new BadRequestException("New password must be different from current password");
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);

        log.info("Password changed for user: {}", email);
    }

    // ─── Admin: list / get / enable-disable ───────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<AdminUserResponse> listUsers(int page, int size) {
        Page<User> result = userRepository.findAll(PageRequest.of(page, size));
        return PagedResponse.<AdminUserResponse>builder()
                .content(result.getContent().stream().map(this::mapToAdminResponse).toList())
                .pageNo(result.getNumber())
                .pageSize(result.getSize())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .last(result.isLast())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public AdminUserResponse getUserById(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));
        return mapToAdminResponse(user);
    }

    @Override
    public AdminUserResponse setAccountDisabled(Long id, boolean disabled) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));
        user.setAccountDisabled(disabled);
        userRepository.save(user);

        // A suspension must take effect immediately, not just at next login —
        // revoke every active refresh token so stale sessions can't renew.
        if (disabled) {
            refreshTokenRepository.deleteByUserId(user.getId());
        }
        log.info("Account {} for user id={}", disabled ? "disabled" : "re-enabled", id);
        return mapToAdminResponse(user);
    }

    // ─── Mapper ───────────────────────────────────────────────────────────────────

    private AdminUserResponse mapToAdminResponse(User user) {
        return AdminUserResponse.builder()
                .id(user.getId())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .email(user.getEmail())
                .mobile(user.getMobile())
                .role(user.getRole().name())
                .emailVerified(user.isEmailVerified())
                .enabled(user.isEnabled())
                .accountDisabled(user.isAccountDisabled())
                .createdAt(user.getCreatedAt())
                .build();
    }

    private UserProfileResponse mapToProfileResponse(User user) {
        return UserProfileResponse.builder()
                .id(user.getId())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .email(user.getEmail())
                .mobile(user.getMobile())
                .role(user.getRole().name())
                .emailVerified(user.isEmailVerified())
                .build();
    }
}
