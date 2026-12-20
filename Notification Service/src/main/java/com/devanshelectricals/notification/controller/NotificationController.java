package com.devanshelectricals.notification.controller;

import com.devanshelectricals.common.exception.UnauthorizedException;
import com.devanshelectricals.common.response.ApiResponse;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.notification.dto.NotificationResponse;
import com.devanshelectricals.notification.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
@Tag(name = "Notifications", description = "Notification history and delivery status")
@SecurityRequirement(name = "Bearer")
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "My notification history")
    public ApiResponse<PagedResponse<NotificationResponse>> mine(
            HttpServletRequest request,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        Object userId = request.getAttribute("userId");
        if (userId == null) {
            throw new UnauthorizedException("A valid access token is required.");
        }
        return ApiResponse.success("Notifications fetched", notificationService.listForUser((Long) userId, page, size));
    }

    @GetMapping(value = "/admin", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "All notifications, optionally by status (PENDING/SENT/FAILED/ABANDONED)")
    public ApiResponse<PagedResponse<NotificationResponse>> all(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Notifications fetched", notificationService.listAll(status, page, size));
    }

    @PostMapping(value = "/admin/{id}/retry", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Retry a failed or abandoned notification now")
    public ApiResponse<NotificationResponse> retry(@PathVariable Long id) {
        return ApiResponse.success("Retry attempted", notificationService.retryNow(id));
    }
}
