package com.schoolmanagement.communication;

import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.communication.dto.ChannelStatusResponse;
import com.schoolmanagement.communication.dto.NotificationResponse;
import com.schoolmanagement.communication.dto.UnreadCountResponse;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * The inbox (NOT-3).
 *
 * <p>Every method here is scoped to the caller and nobody else. There is no
 * endpoint that reads another person's notifications, and no parameter that
 * could be made to: the user comes from the verified token, never from the
 * request. An inbox is the one collection in this application where "show me
 * the school's" would be a privacy incident rather than a feature.
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notifications;
    private final List<NotificationChannel> channels;
    private final CurrentUser currentUser;

    public NotificationService(NotificationRepository notifications,
                               List<NotificationChannel> channels,
                               CurrentUser currentUser) {
        this.notifications = notifications;
        this.channels = List.copyOf(channels);
        this.currentUser = currentUser;
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> inbox(boolean unreadOnly, Pageable pageable) {
        Long userId = requireCaller();

        Page<Notification> page = unreadOnly
                ? notifications.findUnread(userId, pageable)
                : notifications.findInbox(userId, pageable);

        return PageResponse.from(page, this::toResponse);
    }

    /** NOT-3. Cheap by design: one COUNT against a partial index. */
    @Transactional(readOnly = true)
    public UnreadCountResponse unreadCount() {
        return new UnreadCountResponse(notifications.countUnread(requireCaller()));
    }

    /**
     * Marks one notification read.
     *
     * <p>Looks the row up and then checks it belongs to the caller. The tenant
     * filter already stops another school's notification being found; this
     * stops a colleague's, which the tenant filter has no opinion about.
     *
     * <p>Returns 404 rather than 403 for someone else's, deliberately -- the
     * same reasoning as everywhere else in this codebase. A 403 would confirm
     * that a notification with that id exists.
     */
    @Transactional
    public NotificationResponse markRead(UUID id) {
        Long userId = requireCaller();

        Notification notification = notifications.findByUuid(id)
                .filter(candidate -> candidate.getUserId().equals(userId))
                .orElseThrow(() -> ResourceNotFoundException.of("Notification", id));

        notification.markRead(Instant.now());
        return toResponse(notifications.saveAndFlush(notification));
    }

    /**
     * Marks everything in the caller's inbox read.
     *
     * <p>A single bulk UPDATE. The tenant is passed explicitly because bulk
     * JPQL bypasses Hibernate's {@code @TenantId} filter -- see
     * {@link NotificationRepository#markAllRead}.
     */
    @Transactional
    public UnreadCountResponse markAllRead() {
        Long userId = requireCaller();
        int updated = notifications.markAllRead(userId, TenantContext.require(), Instant.now());

        log.info("Marked {} notification(s) read for user {}", updated, userId);
        return new UnreadCountResponse(0);
    }

    /**
     * Which channels can actually deliver (NOT-5).
     *
     * <p>Derived from the registered adapters rather than from a constant, so
     * the "in-app only" banner stops appearing the moment a real adapter is
     * registered, and cannot keep appearing by being forgotten.
     */
    @Transactional(readOnly = true)
    public ChannelStatusResponse channelStatus() {
        List<ChannelStatusResponse.Channel> statuses = channels.stream()
                .map(channel -> new ChannelStatusResponse.Channel(
                        channel.channel(),
                        channel.isAvailable(),
                        channel.isAvailable()
                                ? "Delivering."
                                : "No provider configured. Nothing is sent on this channel."))
                .sorted(Comparator.comparing(status -> status.channel().ordinal()))
                .toList();

        boolean inAppOnly = statuses.stream()
                .noneMatch(status -> status.available()
                        && status.channel() != DeliveryChannel.IN_APP);

        return new ChannelStatusResponse(statuses, inAppOnly);
    }

    /**
     * The caller's user id.
     *
     * <p>Throws rather than returning null: every method here is meaningless
     * without a caller, and an inbox query with a null user id would quietly
     * return nothing instead of failing.
     */
    private Long requireCaller() {
        Long userId = currentUser.id();
        if (userId == null) {
            throw new IllegalStateException(
                    "No authenticated user. The inbox is always scoped to a caller.");
        }
        return userId;
    }

    private NotificationResponse toResponse(Notification notification) {
        return new NotificationResponse(
                notification.getUuid(),
                notification.getType(),
                notification.getTitle(),
                notification.getBody(),
                notification.getLink(),
                notification.getEntityType(),
                notification.isRead(),
                notification.getReadAt(),
                notification.getCreatedAt());
    }
}
