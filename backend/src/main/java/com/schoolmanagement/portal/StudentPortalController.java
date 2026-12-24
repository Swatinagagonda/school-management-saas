package com.schoolmanagement.portal;

import com.schoolmanagement.attendance.dto.AttendanceSummaryResponse;
import com.schoolmanagement.exams.dto.StudentResultResponse;
import com.schoolmanagement.portal.dto.PortalExam;
import com.schoolmanagement.portal.dto.PortalProfile;
import com.schoolmanagement.timetable.dto.TimetableGridResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * A student's view of themselves.
 *
 * <p>No path here takes a student id -- the student is whoever signed in,
 * resolved from the token by {@link PortalAccessResolver} -- so there is
 * nothing to change to see someone else. Needs {@code portal:student}, which
 * a parent does not hold. No fees: {@code STUDENT} is not granted
 * {@code portal:fees} (D1).
 */
@RestController
@RequestMapping("/api/v1/portal/me")
@PreAuthorize("hasAuthority('portal:student')")
@Tag(name = "Portal: student", description = "The signed-in student's own records")
public class StudentPortalController {

    private final PortalService portal;

    public StudentPortalController(PortalService portal) {
        this.portal = portal;
    }

    @GetMapping
    @Operation(summary = "My profile")
    public ResponseEntity<PortalProfile> me() {
        return ResponseEntity.ok(portal.me());
    }

    @GetMapping("/photo")
    @Operation(summary = "My photo")
    public ResponseEntity<byte[]> photo() {
        return portal.myPhoto()
                .map(photo -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(photo.contentType()))
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePrivate())
                        .header("X-Content-Type-Options", "nosniff")
                        .body(photo.content()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/attendance")
    @Operation(summary = "My attendance summary; defaults to this session so far")
    public ResponseEntity<AttendanceSummaryResponse> attendance(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(portal.myAttendance(from, to));
    }

    @GetMapping("/results")
    @Operation(summary = "Published exams I have a result for")
    public ResponseEntity<List<PortalExam>> results() {
        return ResponseEntity.ok(portal.myResults());
    }

    @GetMapping("/progress")
    @Operation(summary = "My progress this year: attendance and my own marks subject by subject; no rank, no class average")
    public ResponseEntity<com.schoolmanagement.portal.dto.PortalProgress> progress() {
        return ResponseEntity.ok(portal.myProgress());
    }

    @GetMapping("/results/{examId}")
    @Operation(summary = "My result in one published exam")
    public ResponseEntity<StudentResultResponse> result(@PathVariable UUID examId) {
        return ResponseEntity.ok(portal.myResult(examId));
    }

    @GetMapping("/timetable")
    @Operation(summary = "My section timetable this session")
    public ResponseEntity<TimetableGridResponse> timetable() {
        return ResponseEntity.ok(portal.myTimetable());
    }

    @GetMapping("/homework")
    @Operation(summary = "My homework: my own section's only, soonest due first")
    public ResponseEntity<List<com.schoolmanagement.homework.dto.HomeworkDtos.HomeworkResponse>> homework() {
        return ResponseEntity.ok(portal.myHomework());
    }

    @GetMapping("/homework/files/{fileId}")
    @Operation(summary = "An attachment of my homework")
    public ResponseEntity<byte[]> homeworkFile(@PathVariable UUID fileId) {
        return com.schoolmanagement.homework.HomeworkFiles.send(portal.myHomeworkFile(fileId));
    }
}
