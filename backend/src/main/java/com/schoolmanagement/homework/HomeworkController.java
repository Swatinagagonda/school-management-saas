package com.schoolmanagement.homework;

import com.schoolmanagement.homework.dto.HomeworkDtos.HomeworkLists;
import com.schoolmanagement.homework.dto.HomeworkDtos.HomeworkRequest;
import com.schoolmanagement.homework.dto.HomeworkDtos.HomeworkResponse;
import com.schoolmanagement.homework.dto.HomeworkDtos.PostOption;
import com.schoolmanagement.homework.dto.HomeworkDtos.RepeatRequest;
import com.schoolmanagement.homework.dto.HomeworkDtos.TeacherSummary;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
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
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Homework for staff. Posting and changing need {@code homework:post} and are the poster's own; reading needs
 * {@code homework:read}; deleting is the poster's own. The admin and principal have no homework (owner, 2026-11-06).
 */
@RestController
@RequestMapping("/api/v1/homework")
@Tag(name = "Homework", description = "Homework teachers set, for their own class, section and subject")
public class HomeworkController {

    private final HomeworkService service;
    private final HomeworkAlertService alerts;

    public HomeworkController(HomeworkService service, HomeworkAlertService alerts) {
        this.service = service;
        this.alerts = alerts;
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('homework:post')")
    @Operation(summary = "The teacher's dashboard card: posted this week, and today's subjects for their class")
    public ResponseEntity<TeacherSummary> summary() {
        return ResponseEntity.ok(service.summary());
    }

    @PostMapping("/{id}/send-now")
    @PreAuthorize("hasAuthority('homework:post')")
    @Operation(summary = "Send your urgent homework to families at once; it is left out of the evening message")
    public ResponseEntity<HomeworkResponse> sendNow(@PathVariable UUID id) {
        return ResponseEntity.ok(alerts.sendNow(id));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('homework:read')")
    @Operation(summary = "The caller's own homework, and their class's as class teacher")
    public ResponseEntity<HomeworkLists> lists() {
        return ResponseEntity.ok(service.lists());
    }

    @GetMapping("/options")
    @PreAuthorize("hasAuthority('homework:post')")
    @Operation(summary = "The caller's own sections and subjects this year, for the Post homework form")
    public ResponseEntity<List<PostOption>> options() {
        return ResponseEntity.ok(service.options());
    }

    @GetMapping("/next-school-day")
    @PreAuthorize("hasAuthority('homework:post')")
    @Operation(summary = "The next school day after a day (today if not given): working days and holidays")
    public ResponseEntity<LocalDate> nextSchoolDay(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from) {
        return ResponseEntity.ok(service.nextSchoolDay(from));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('homework:post')")
    @Operation(summary = "Post homework for one subject to one or more of your sections")
    public ResponseEntity<HomeworkResponse> post(@Valid @RequestBody HomeworkRequest request) {
        return ResponseEntity.ok(service.post(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('homework:post')")
    @Operation(summary = "Change your own homework: text, due day, sections")
    public ResponseEntity<HomeworkResponse> update(@PathVariable UUID id, @Valid @RequestBody HomeworkRequest request) {
        return ResponseEntity.ok(service.update(id, request));
    }

    @PostMapping("/{id}/repeat")
    @PreAuthorize("hasAuthority('homework:post')")
    @Operation(summary = "Post your homework again, with its attachments, for a new day")
    public ResponseEntity<HomeworkResponse> repeat(@PathVariable UUID id, @Valid @RequestBody RepeatRequest request) {
        return ResponseEntity.ok(service.repeat(id, request.dueOn()));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('homework:post')")
    @Operation(summary = "Delete your own homework")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(path = "/{id}/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('homework:post')")
    @Operation(summary = "Attach a PDF or a photo (up to 3, 5 MB each) to your homework")
    public ResponseEntity<HomeworkResponse> addFile(@PathVariable UUID id, @RequestParam("file") MultipartFile file)
            throws IOException {
        return ResponseEntity.ok(service.addFile(id, file.getOriginalFilename(), file.getBytes()));
    }

    @DeleteMapping("/files/{fileId}")
    @PreAuthorize("hasAuthority('homework:post')")
    @Operation(summary = "Remove an attachment from your homework")
    public ResponseEntity<HomeworkResponse> removeFile(@PathVariable UUID fileId) {
        return ResponseEntity.ok(service.removeFile(fileId));
    }

    @GetMapping("/files/{fileId}")
    @PreAuthorize("hasAuthority('homework:read')")
    @Operation(summary = "An attachment, for its poster or its class teacher")
    public ResponseEntity<byte[]> file(@PathVariable UUID fileId) {
        return HomeworkFiles.send(service.staffFile(fileId));
    }
}
