package com.devanshelectricals.user.service;

import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.user.dto.request.ChangePasswordRequest;
import com.devanshelectricals.user.dto.request.UpdateProfileRequest;
import com.devanshelectricals.user.dto.response.AdminUserResponse;
import com.devanshelectricals.user.dto.response.UserProfileResponse;
import org.springframework.transaction.annotation.Transactional;

public interface UserService {

    @Transactional(readOnly = true)
    UserProfileResponse getUserProfile(String email);

    UserProfileResponse updateProfile(String email, UpdateProfileRequest request);

    void changePassword(String email, ChangePasswordRequest request);

    // ───────────────────────────────────────────────────────── admin operations

    @Transactional(readOnly = true)
    PagedResponse<AdminUserResponse> listUsers(int page, int size);

    @Transactional(readOnly = true)
    AdminUserResponse getUserById(Long id);

    /** Admin lock/unlock — independent of the user's own email-verification state. */
    AdminUserResponse setAccountDisabled(Long id, boolean disabled);
}
