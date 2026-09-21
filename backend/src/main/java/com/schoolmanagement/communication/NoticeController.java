package com.schoolmanagement.communication;

import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.communication.dto.NoticeRequest;
import com.schoolmanagement.communication.dto.NoticeResponse;
import com.schoolmanagement.communication.dto.PublishNoticeResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/**
 * Notices (NOT-1, NOT-2).
 *
 * <p>Two permissions, two jobs. {@code notice:read} sees the board -- what is
 * published and currently live. {@code notice:manage} writes, publishes and
 * retires, and is the only way to see a draft at all.
 *
 * <p>That split is NOT-2 taken literally. "Drafts are not visible" has to mean
 * the server does not serve them, not that the UI hides them: a half-written
 * notice about a fee increase is exactly the sort of thing that must not be
 * one curl away.
 */
@RestController
@RequestMapping("/api/v1/notices")
@Tag(name = "Notices", description = "School notices and their audiences")
public class NoticeController {

    /** Matches the cap used by the other list endpoints in this API. */
    private static final int MAX_PAGE_SIZE = 100;

    private final NoticeService noticeService;

    public NoticeController(NoticeService noticeService) {
        this.noticeService = noticeService;
    }

    /**
     * The board: published notices that are live right now.
     *
     * <p>The default landing for anyone who merely reads. Expired and
     * scheduled-for-later notices are filtered in SQL, so they never travel.
     */
    @GetMapping("/board")
    @PreAuthorize("hasAuthority('notice:read')")
    @Operation(summary = "Notices that are live right now, pinned first")
    public ResponseEntity<List<NoticeResponse>> board() {
        return ResponseEntity.ok(noticeService.board());
    }

    @GetMapping
    @PreAuthorize("hasAuthority('notice:manage')")
    @Operation(summary = "All notices including drafts; for staff who manage them")
    public ResponseEntity<PageResponse<NoticeResponse>> list(
            @RequestParam(required = false) NoticeStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        Pageable pageable = PageRequest.of(
                Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE));
        return ResponseEntity.ok(noticeService.list(status, pageable));
    }

    /**
     * One notice.
     *
     * <p>Behind {@code notice:manage} because a draft is reachable here by id.
     * The board endpoint is what read-only staff use, and it only ever returns
     * published, current notices.
     */
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('notice:manage')")
    @Operation(summary = "One notice, draft or published")
    public ResponseEntity<NoticeResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(noticeService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('notice:manage')")
    @Operation(summary = "Compose a notice; created as a draft and sends nothing")
    public ResponseEntity<NoticeResponse> create(@Valid @RequestBody NoticeRequest request) {
        NoticeResponse created = noticeService.create(request);
        return ResponseEntity.created(URI.create("/api/v1/notices/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('notice:manage')")
    @Operation(summary = "Edit a draft; refused once published")
    public ResponseEntity<NoticeResponse> update(@PathVariable UUID id,
                                                 @Valid @RequestBody NoticeRequest request) {
        return ResponseEntity.ok(noticeService.update(id, request));
    }

    /**
     * NOT-2. Releases the notice and fans it out.
     *
     * <p>Returns what the fan-out achieved, not just a 200: publishing to an
     * audience that holds no accounts succeeds and reaches nobody, and the
     * response says so rather than leaving a school to assume otherwise.
     */
    @PostMapping("/{id}/publish")
    @PreAuthorize("hasAuthority('notice:manage')")
    @Operation(summary = "Publish a notice and report how many inboxes it reached")
    public ResponseEntity<PublishNoticeResponse> publish(@PathVariable UUID id) {
        return ResponseEntity.ok(noticeService.publish(id));
    }

    @PostMapping("/{id}/archive")
    @PreAuthorize("hasAuthority('notice:manage')")
    @Operation(summary = "Take a notice off the board; delivered copies are untouched")
    public ResponseEntity<NoticeResponse> archive(@PathVariable UUID id) {
        return ResponseEntity.ok(noticeService.archive(id));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('notice:manage')")
    @Operation(summary = "Delete a draft; a published notice must be archived instead")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        noticeService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
