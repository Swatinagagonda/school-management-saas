package com.schoolmanagement.communication;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.schoolclass.SchoolClass;
import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.communication.dto.NoticeRequest;
import com.schoolmanagement.communication.dto.NoticeResponse;
import com.schoolmanagement.communication.dto.PublishNoticeResponse;
import com.schoolmanagement.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Composing, publishing and retiring notices (NOT-1, NOT-2).
 *
 * <p>Publication is the operation that matters. Everything before it is a
 * document somebody is drafting; publication is the moment it becomes
 * something people were told, and it fans out into inboxes that cannot be
 * un-written. That is why it is one-way, why it has its own endpoint, and why
 * it reports back how many people it actually reached.
 */
@Service
public class NoticeService {

    private static final Logger log = LoggerFactory.getLogger(NoticeService.class);

    /**
     * Where a notice notification takes its recipient.
     *
     * <p>Must be a path the recipient can actually open. The notification
     * carries the notice's id in {@code entityId}, so a future per-notice
     * screen can use it without this link having to lie in the meantime.
     */
    private static final String NOTICE_BOARD_PATH = "/notices";

    /** Where a portal-only recipient reads notices: the staff board refuses them. */
    private static final String PORTAL_NOTICES_PATH = "/portal/notices";

    private final NoticeRepository notices;
    private final AcademicStructureService academics;
    private final AudienceResolver audiences;
    private final NotificationDispatcher dispatcher;
    private final CurrentUser currentUser;

    public NoticeService(NoticeRepository notices,
                         AcademicStructureService academics,
                         AudienceResolver audiences,
                         NotificationDispatcher dispatcher,
                         CurrentUser currentUser) {
        this.notices = notices;
        this.academics = academics;
        this.audiences = audiences;
        this.dispatcher = dispatcher;
        this.currentUser = currentUser;
    }

    // =====================================================================
    // Reading
    // =====================================================================

    /**
     * The management list: everything, drafts included.
     *
     * <p>Behind {@code notice:manage}. A draft is working material and staff
     * with read-only access have no business seeing it -- NOT-2 says drafts
     * are not visible, and "not visible" has to mean not served, not merely
     * not rendered.
     */
    @Transactional(readOnly = true)
    public PageResponse<NoticeResponse> list(NoticeStatus status, Pageable pageable) {
        return PageResponse.from(notices.findForBoard(status, pageable), this::toResponse);
    }

    /** The board: what is live right now, pinned first (NOT-2). */
    @Transactional(readOnly = true)
    public List<NoticeResponse> board() {
        return notices.findCurrent(Instant.now()).stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * The board as a family sees it (portal).
     *
     * <p>The same "current" as {@link #board()} -- published, and inside its
     * window -- so drafts, archived, scheduled and expired notices never
     * appear. Narrowed to what is addressed to this reader: everyone, their
     * side of the portal, or a class or section one of their children is in.
     * Notices for staff and teachers are never included, whoever asks.
     *
     * @param parent     the reader sees PARENTS notices
     * @param student    the reader sees STUDENTS notices
     * @param classIds   classes the reader's children are enrolled in
     * @param sectionIds sections the reader's children are enrolled in
     */
    @Transactional(readOnly = true)
    public List<NoticeResponse> portalBoard(boolean parent, boolean student,
                                            Collection<Long> classIds, Collection<Long> sectionIds) {
        return notices.findCurrent(Instant.now()).stream()
                .filter(notice -> switch (notice.getAudience()) {
                    case ALL -> true;
                    case PARENTS -> parent;
                    case STUDENTS -> student;
                    case CLASS -> notice.getTargetClass() != null
                            && classIds.contains(notice.getTargetClass().getId());
                    case SECTION -> notice.getTargetSection() != null
                            && sectionIds.contains(notice.getTargetSection().getId());
                    case STAFF, TEACHERS -> false;
                })
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public NoticeResponse get(UUID id) {
        return toResponse(find(id));
    }

    // =====================================================================
    // Writing
    // =====================================================================

    @Transactional
    public NoticeResponse create(NoticeRequest request) {
        Notice notice = new Notice(request.title(), request.content(), request.audience());
        applyTargeting(notice, request);
        applyWindow(notice, request);
        notice.setPinned(request.pinned());

        Notice saved = notices.saveAndFlush(notice);
        log.info("Created notice {} ({}) for audience {}",
                saved.getId(), saved.getTitle(), saved.getAudience());
        return toResponse(saved);
    }

    /**
     * Edits a draft.
     *
     * <p>Refused once published. The notifications already in people's inboxes
     * carry a copy of the text as it stood, so editing afterwards would leave
     * the board and the inbox disagreeing about what the school said -- and
     * the inbox is the version people actually read.
     */
    @Transactional
    public NoticeResponse update(UUID id, NoticeRequest request) {
        Notice notice = find(id);

        if (!notice.getStatus().isEditable()) {
            throw new BusinessRuleException(
                    "%s has already been %s and can no longer be edited. Publish a new notice instead."
                            .formatted(notice.getTitle(),
                                    notice.getStatus().name().toLowerCase()));
        }

        notice.setTitle(request.title());
        notice.setContent(request.content());
        notice.setAudience(request.audience());
        applyTargeting(notice, request);
        applyWindow(notice, request);
        notice.setPinned(request.pinned());

        return toResponse(notices.saveAndFlush(notice));
    }

    /**
     * Releases a notice and tells its audience (NOT-2).
     *
     * <p>One-way, and it reports what it achieved rather than just succeeding.
     * A notice addressed to parents publishes cleanly and reaches nobody at
     * present; the response says so in words the UI shows unchanged.
     *
     * <p><strong>Delivery is immediate; the window governs the board only.</strong>
     * Publishing is the act of telling people, so the fan-out happens now even
     * when {@code publishFrom} is in the future -- the notice simply does not
     * appear on the board until then. Deferring the fan-out as well would need
     * a scheduler, and a notice nobody is told about until a job runs is a
     * different feature from the one NOT-2 asks for.
     *
     * <p>An already-expired notice is the one case that cannot mean anything,
     * and is refused. Publishing it would put something in four hundred
     * inboxes that the board will never show, which is never what the author
     * intended -- it is a mistyped date.
     */
    @Transactional
    public PublishNoticeResponse publish(UUID id) {
        Notice notice = find(id);

        if (notice.getStatus() == NoticeStatus.ARCHIVED) {
            throw new BusinessRuleException(
                    "%s has been archived and cannot be published".formatted(notice.getTitle()));
        }
        if (notice.isPublished()) {
            throw new BusinessRuleException(
                    "%s is already published".formatted(notice.getTitle()));
        }

        Instant now = Instant.now();
        if (notice.getPublishUntil() != null && !notice.getPublishUntil().isAfter(now)) {
            throw new BusinessRuleException(
                    "%s stopped being current on %s, so publishing it now would notify everyone "
                            .formatted(notice.getTitle(), notice.getPublishUntil())
                            + "about something the notice board will never show. "
                            + "Change the end of its window first.");
        }

        notice.publish(currentUser.id(), now);
        Notice saved = notices.saveAndFlush(notice);

        AudienceResolver.Audience audience = audiences.resolve(
                saved.getAudience(),
                saved.getTargetClass() == null ? null : saved.getTargetClass().getId(),
                saved.getTargetSection() == null ? null : saved.getTargetSection().getId());
        NotificationDispatcher.FanOut fanOut = dispatcher.dispatch(
                audience,
                new NotificationDispatcher.Message(
                        NotificationType.NOTICE,
                        saved.getTitle(),
                        saved.getContent(),
                        "Notice", saved.getId(),
                        // The board, not a per-notice path.
                        //
                        // A recipient holds notice:read, and GET /notices/{id}
                        // is behind notice:manage -- so a deep link would be
                        // refused for exactly the people it is sent to. The
                        // board is the read surface, it shows the notice in
                        // full, and everyone who receives this can open it.
                        // entityId still records which notice it was.
                        //
                        // Portal recipients hold no notice:read, so the staff
                        // board would refuse them too: they get the portal's
                        // own, audience-filtered notice page instead.
                        NOTICE_BOARD_PATH, PORTAL_NOTICES_PATH));

        log.info("Published notice {} to {} recipient(s)", saved.getId(), fanOut.recipients());

        return new PublishNoticeResponse(
                toResponse(saved),
                fanOut.recipients(),
                fanOut.channelOutcomes(),
                deliveryNote(fanOut));
    }

    /**
     * Retires a notice from the board.
     *
     * <p>Notifications already delivered are left alone. Deleting somebody's
     * copy of what they were told is not withdrawal, it is rewriting the
     * record.
     */
    @Transactional
    public NoticeResponse archive(UUID id) {
        Notice notice = find(id);
        notice.archive();
        return toResponse(notices.saveAndFlush(notice));
    }

    /**
     * Deletes a notice outright.
     *
     * <p>Only a draft. A published notice is part of what the school has said
     * and archiving is the honest way to take it down.
     */
    @Transactional
    public void delete(UUID id) {
        Notice notice = find(id);

        if (notice.isPublished()) {
            throw new BusinessRuleException(
                    "%s has been published and cannot be deleted. Archive it instead."
                            .formatted(notice.getTitle()));
        }
        notices.delete(notice);
        log.info("Deleted draft notice {}", notice.getId());
    }

    // =====================================================================
    // Internals
    // =====================================================================

    private Notice find(UUID id) {
        return notices.findByUuid(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Notice", id));
    }

    /**
     * Attaches the class or section a targeted notice is for.
     *
     * <p>The database enforces the same rule, but doing it here turns a
     * constraint violation into a message that names the problem. A 500 from
     * {@code ck_notices_target} tells the author nothing.
     */
    private void applyTargeting(Notice notice, NoticeRequest request) {
        NoticeAudience audience = request.audience();

        if (!audience.requiresTarget()) {
            if (request.targetClassId() != null || request.targetSectionId() != null) {
                throw new BusinessRuleException(
                        "A %s notice goes to everyone in that group, so it cannot also name a class or section"
                                .formatted(audience.name().toLowerCase()));
            }
            notice.setTargetClass(null);
            notice.setTargetSection(null);
            return;
        }

        if (audience == NoticeAudience.CLASS) {
            if (request.targetClassId() == null) {
                throw new BusinessRuleException("A class notice must name the class");
            }
            if (request.targetSectionId() != null) {
                throw new BusinessRuleException(
                        "A class notice covers every section, so it cannot also name one");
            }
            SchoolClass target = academics.findClass(request.targetClassId());
            notice.setTargetClass(target);
            notice.setTargetSection(null);
            return;
        }

        if (request.targetSectionId() == null) {
            throw new BusinessRuleException("A section notice must name the section");
        }
        if (request.targetClassId() != null) {
            throw new BusinessRuleException(
                    "A section notice already implies its class, so it cannot also name one");
        }
        Section target = academics.findSection(request.targetSectionId());
        notice.setTargetSection(target);
        notice.setTargetClass(null);
    }

    private void applyWindow(Notice notice, NoticeRequest request) {
        if (request.publishFrom() != null && request.publishUntil() != null
                && !request.publishUntil().isAfter(request.publishFrom())) {
            throw new BusinessRuleException(
                    "The notice would expire before it appeared: "
                            + "the end of the window must be after the start");
        }
        notice.setPublishFrom(request.publishFrom());
        notice.setPublishUntil(request.publishUntil());
    }

    /** Plain language for the UI, decided once here rather than in React. */
    private String deliveryNote(NotificationDispatcher.FanOut fanOut) {
        if (fanOut.recipients() == 0) {
            return fanOut.skippedReason();
        }
        return "Delivered to %d in-app inbox%s. Email, SMS and WhatsApp are not configured yet."
                .formatted(fanOut.recipients(), fanOut.recipients() == 1 ? "" : "es");
    }

    private NoticeResponse toResponse(Notice notice) {
        SchoolClass targetClass = notice.getTargetClass();
        Section targetSection = notice.getTargetSection();

        return new NoticeResponse(
                notice.getUuid(),
                notice.getTitle(),
                notice.getContent(),
                notice.getAudience(),
                audienceLabel(notice),
                // Every audience now resolves to accounts; whether a given
                // publication reached anyone is the fan-out count, reported
                // at publish time with the reason when it was nobody.
                true,
                targetClass == null ? null : targetClass.getUuid(),
                targetClass == null ? null : targetClass.getName(),
                targetSection == null ? null : targetSection.getUuid(),
                targetSection == null ? null : targetSection.displayName(),
                notice.getPublishFrom(),
                notice.getPublishUntil(),
                notice.getStatus(),
                notice.isPinned(),
                notice.isCurrentAt(Instant.now()),
                notice.getPublishedAt(),
                notice.getCreatedAt());
    }

    private String audienceLabel(Notice notice) {
        return switch (notice.getAudience()) {
            case ALL -> "Everyone";
            case STAFF -> "All staff";
            case TEACHERS -> "Teachers";
            case PARENTS -> "Parents";
            case STUDENTS -> "Students";
            case CLASS -> notice.getTargetClass() == null
                    ? "One class" : notice.getTargetClass().getName();
            case SECTION -> notice.getTargetSection() == null
                    ? "One section" : notice.getTargetSection().displayName();
        };
    }
}
