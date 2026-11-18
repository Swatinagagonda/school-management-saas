package com.schoolmanagement.timetable;

import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.timetable.dto.PeriodSlotRequest;
import com.schoolmanagement.timetable.dto.PeriodSlotResponse;
import com.schoolmanagement.timetable.dto.TimetableEntryRequest;
import com.schoolmanagement.timetable.dto.TimetableEntryResponse;
import com.schoolmanagement.timetable.dto.TimetableGridResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
 * Period slots and the weekly timetable.
 *
 * <p>Two permissions, two jobs. {@code timetable:read} looks at a grid --
 * every teacher holds it, because a teacher who cannot see their own week is
 * not much use. {@code timetable:manage} edits the bell schedule and the grid.
 *
 * <p>No session parameter anywhere: an entry always belongs to the school's
 * current session, and the tenant comes from the verified token.
 */
@RestController
@RequestMapping("/api/v1/timetable")
@Tag(name = "Timetable", description = "Period slots and the weekly timetable")
public class TimetableController {

    private final TimetableService timetableService;
    private final PeriodSlotService periodSlotService;

    public TimetableController(TimetableService timetableService,
                               PeriodSlotService periodSlotService) {
        this.timetableService = timetableService;
        this.periodSlotService = periodSlotService;
    }

    // ----------------------------------------------------------- bell schedule

    @GetMapping("/period-slots")
    @PreAuthorize("hasAuthority('timetable:read')")
    @Operation(summary = "The bell schedule, in bell order; breaks included")
    public ResponseEntity<List<PeriodSlotResponse>> periodSlots() {
        return ResponseEntity.ok(periodSlotService.list());
    }

    @PostMapping("/period-slots")
    @PreAuthorize("hasAuthority('timetable:manage')")
    @Operation(summary = "Add a period; overlapping times are refused")
    public ResponseEntity<PeriodSlotResponse> createSlot(
            @Valid @RequestBody PeriodSlotRequest request) {
        PeriodSlotResponse created = periodSlotService.create(request);
        return ResponseEntity
                .created(URI.create("/api/v1/timetable/period-slots/" + created.id()))
                .body(created);
    }

    @PutMapping("/period-slots/{id}")
    @PreAuthorize("hasAuthority('timetable:manage')")
    @Operation(summary = "Update a period")
    public ResponseEntity<PeriodSlotResponse> updateSlot(
            @PathVariable UUID id, @Valid @RequestBody PeriodSlotRequest request) {
        return ResponseEntity.ok(periodSlotService.update(id, request));
    }

    @DeleteMapping("/period-slots/{id}")
    @PreAuthorize("hasAuthority('timetable:manage')")
    @Operation(summary = "Remove a period; refused while lessons are scheduled in it")
    public ResponseEntity<Void> deleteSlot(@PathVariable UUID id) {
        periodSlotService.delete(id);
        return ResponseEntity.noContent().build();
    }

    // ------------------------------------------------------------------ grids

    /**
     * TTB-4, section view.
     *
     * <p>Returns the axes and a flat list of lessons rather than a pivoted
     * array -- see {@link TimetableGridResponse} for why.
     */
    @GetMapping
    @PreAuthorize("hasAuthority('timetable:read')")
    @Operation(summary = "One section's week")
    public ResponseEntity<TimetableGridResponse> forSection(@RequestParam UUID sectionId) {
        return ResponseEntity.ok(timetableService.forSection(sectionId));
    }

    /**
     * My timetable (owner, 2026-11-18): the signed-in teacher's own week this school year, read-only,
     * found from their account. Before "/teacher/{staffId}" so "mine" is never read as an id.
     */
    @GetMapping("/mine")
    @PreAuthorize("hasAuthority('timetable:read')")
    @Operation(summary = "My own week as a teacher, this school year")
    public ResponseEntity<TimetableGridResponse> mine(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(timetableService.forSignedInTeacher(principal.getId()));
    }

    /** TTB-4, teacher view. The same data from the other direction. */
    // Any teacher by id: the office only, admin and principal (owner, 2026-11-19). Both existing
    // permissions are needed; a teacher has no staff:read and uses /mine for their own week.
    @GetMapping("/teacher/{staffId}")
    @PreAuthorize("hasAuthority('timetable:read') and hasAuthority('staff:read')")
    @Operation(summary = "One teacher's week, across every class they teach")
    public ResponseEntity<TimetableGridResponse> forTeacher(@PathVariable UUID staffId) {
        return ResponseEntity.ok(timetableService.forTeacher(staffId));
    }

    // ---------------------------------------------------------------- entries

    /**
     * Schedules a lesson.
     *
     * <p>Returns {@code 409 DUPLICATE_RESOURCE} naming the conflict when the
     * teacher or the section is already booked in that slot (TTB-3).
     */
    @PostMapping("/entries")
    @PreAuthorize("hasAuthority('timetable:manage')")
    @Operation(summary = "Schedule a lesson; a double-booking is refused with the clash named")
    public ResponseEntity<TimetableEntryResponse> createEntry(
            @Valid @RequestBody TimetableEntryRequest request) {
        TimetableEntryResponse created = timetableService.create(request);
        return ResponseEntity
                .created(URI.create("/api/v1/timetable/entries/" + created.id()))
                .body(created);
    }

    @PutMapping("/entries/{id}")
    @PreAuthorize("hasAuthority('timetable:manage')")
    @Operation(summary = "Move or restaff a lesson within its own section")
    public ResponseEntity<TimetableEntryResponse> updateEntry(
            @PathVariable UUID id, @Valid @RequestBody TimetableEntryRequest request) {
        return ResponseEntity.ok(timetableService.update(id, request));
    }

    @DeleteMapping("/entries/{id}")
    @PreAuthorize("hasAuthority('timetable:manage')")
    @Operation(summary = "Clear a slot")
    public ResponseEntity<Void> deleteEntry(@PathVariable UUID id) {
        timetableService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
