package com.schoolmanagement.portal;

import com.schoolmanagement.portal.dto.PortalDashboard;
import com.schoolmanagement.portal.dto.PortalNotice;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * What parents and students share: the first screen, and the board.
 *
 * <p>The board here is never the staff board. Staff notices go through
 * {@code notice:read}, which no portal role holds; this one shows only what
 * is addressed to the reader (see {@link PortalService#notices()}).
 */
@RestController
@RequestMapping("/api/v1/portal")
@PreAuthorize("hasAnyAuthority('portal:parent', 'portal:student')")
@Tag(name = "Portal", description = "Dashboard and notices for parents and students")
public class PortalController {

    private final PortalService portal;

    public PortalController(PortalService portal) {
        this.portal = portal;
    }

    @GetMapping("/dashboard")
    @Operation(summary = "One card per child, or the student's own")
    public ResponseEntity<PortalDashboard> dashboard() {
        return ResponseEntity.ok(portal.dashboard());
    }

    @GetMapping("/homework/due-next")
    @Operation(summary = "Homework due on the next school day, child by child (or the student's own)")
    public ResponseEntity<com.schoolmanagement.homework.dto.HomeworkDtos.DueNext> homeworkDueNext() {
        return ResponseEntity.ok(portal.homeworkDueNext());
    }

    @GetMapping("/notices")
    @Operation(summary = "Current notices addressed to this reader; never drafts, never staff notices")
    public ResponseEntity<List<PortalNotice>> notices() {
        return ResponseEntity.ok(portal.notices());
    }
}
