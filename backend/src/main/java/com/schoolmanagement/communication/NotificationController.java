package com.schoolmanagement.communication;

import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.communication.dto.ChannelStatusResponse;
import com.schoolmanagement.communication.dto.NotificationResponse;
import com.schoolmanagement.communication.dto.UnreadCountResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * The notification inbox (NOT-3).
 *
 * <p><strong>No permission annotation anywhere, and that is correct.</strong>
 * Every other endpoint in this API asks "may you do this?"; this one is
 * answered entirely by "who are you?". Your own inbox is not a capability
 * somebody grants you, and requiring a permission would mean a school could
 * accidentally configure a role that cannot read its own notifications.
 *
 * <p>{@code @PreAuthorize("isAuthenticated()")} is stated explicitly rather
 * than left to the filter chain's default, so that the intent is visible here
 * and a change to the chain cannot quietly open these up.
 */
@RestController
@RequestMapping("/api/v1/notifications")
@Tag(name = "Notifications", description = "The caller's own notification inbox")
public class NotificationController {

    private static final int MAX_PAGE_SIZE = 100;

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "The caller's notifications, newest first")
    public ResponseEntity<PageResponse<NotificationResponse>> inbox(
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        Pageable pageable = PageRequest.of(
                Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE));
        return ResponseEntity.ok(notificationService.inbox(unreadOnly, pageable));
    }

    /**
     * NOT-3. The badge.
     *
     * <p>Separate from the inbox because the UI polls it on every page and
     * must not drag twenty notifications along for a single integer.
     */
    @GetMapping("/unread-count")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "How many unread notifications the caller has")
    public ResponseEntity<UnreadCountResponse> unreadCount() {
        return ResponseEntity.ok(notificationService.unreadCount());
    }

    @PatchMapping("/{id}/read")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Mark one notification read; another user's returns 404")
    public ResponseEntity<NotificationResponse> markRead(@PathVariable UUID id) {
        return ResponseEntity.ok(notificationService.markRead(id));
    }

    @PostMapping("/read-all")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Mark every notification in the caller's inbox read")
    public ResponseEntity<UnreadCountResponse> markAllRead() {
        return ResponseEntity.ok(notificationService.markAllRead());
    }

    /**
     * Which channels actually deliver (NOT-5).
     *
     * <p>Serves the "in-app only" banner from the registered adapters, so the
     * UI states the truth rather than a hard-coded assumption that somebody
     * will forget to update.
     */
    @GetMapping("/channels")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Delivery channels and whether each one is configured")
    public ResponseEntity<ChannelStatusResponse> channels() {
        return ResponseEntity.ok(notificationService.channelStatus());
    }
}
