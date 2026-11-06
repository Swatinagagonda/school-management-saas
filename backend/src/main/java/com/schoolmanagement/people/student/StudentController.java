package com.schoolmanagement.people.student;

import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.people.enquiry.EnquiryService;
import com.schoolmanagement.people.enrollment.ClassScope;
import com.schoolmanagement.people.guardian.dto.GuardianMatch;
import com.schoolmanagement.people.guardian.dto.GuardianRequest;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.people.student.dto.StudentRequest;
import com.schoolmanagement.people.student.dto.StudentSummary;
import com.schoolmanagement.people.student.dto.UpdateStudentStatusRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.time.Duration;
import java.net.URI;
import java.util.List;
import java.util.UUID;

/**
 * Students of the caller's school.
 *
 * <p>No school id parameter anywhere, and no ownership check in any method:
 * the tenant comes from the verified token, Hibernate filters every query by
 * it, and a PostgreSQL policy enforces the same rule independently.
 */
@RestController
@RequestMapping("/api/v1/students")
@Tag(name = "Students", description = "Students of the authenticated user's school")
public class StudentController {

    /**
     * Hard cap on page size.
     *
     * <p>A security control as much as a performance one: without it,
     * {@code size=1000000} is both a denial-of-service and a bulk-extraction
     * tool for personal data about children.
     */
    private static final int MAX_PAGE_SIZE = 100;

    /**
     * {@code name} is first name then last name; {@code class} is the current
     * class and section, which is not a column and is ordered by the search
     * itself.
     */
    private static final List<String> SORTABLE_FIELDS =
            List.of("firstName", "lastName", "admissionNumber", "admissionDate", "createdAt",
                    "dateOfBirth", "name", "class");

    private final StudentService studentService;
    private final EnquiryService enquiryService;

    public StudentController(StudentService studentService, EnquiryService enquiryService) {
        this.studentService = studentService;
        this.enquiryService = enquiryService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('student:read')")
    @Operation(summary = "Search students with paging, sorting and filters")
    public ResponseEntity<PageResponse<StudentSummary>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) StudentStatus status,
            @RequestParam(required = false) Gender gender,
            @RequestParam(required = false) UUID campusId,
            @RequestParam(required = false) UUID classId,
            @RequestParam(required = false) UUID sectionId,
            @RequestParam(defaultValue = "false") boolean unplaced,
            @RequestParam(defaultValue = "false") boolean former,
            @RequestParam(required = false) java.time.LocalDate leftFrom,
            @RequestParam(required = false) java.time.LocalDate leftTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "lastName,asc") String sort) {

        String[] parts = sort.split(",", 2);
        Sort.Direction byClass = !parts[0].trim().equals("class") ? null
                : parts.length > 1 && parts[1].trim().equalsIgnoreCase("desc") ? Sort.Direction.DESC
                : Sort.Direction.ASC;
        return ResponseEntity.ok(studentService.searchIn(search, status, gender,
                new ClassScope(campusId, classId, sectionId), pageable(page, size, sort), byClass, unplaced,
                former ? StudentSpecifications.formerStudents(leftFrom, leftTo) : null));
    }

    /**
     * Parents already on file with this phone number, for linking a sibling.
     *
     * <p>Declared before {@code /{id}} for readability only; Spring prefers the
     * literal path either way.
     */
    @GetMapping("/guardian-matches")
    @PreAuthorize("hasAnyAuthority('student:create', 'student:update')")
    @Operation(summary = "Find guardians already on file by phone number")
    public ResponseEntity<List<GuardianMatch>> guardianMatches(
            @RequestParam(required = false) String phone) {
        return ResponseEntity.ok(studentService.findGuardianMatches(phone));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('student:read')")
    @Operation(summary = "Fetch one student of your school")
    public ResponseEntity<StudentDetail> get(@PathVariable UUID id) {
        return ResponseEntity.ok(studentService.get(id));
    }

    /**
     * With {@code enquiryId}, the admission also marks that enquiry admitted,
     * in the same transaction -- which is also why it needs enquiry:manage.
     */
    @PostMapping
    @PreAuthorize("hasAuthority('student:create') and (#enquiryId == null or hasAuthority('enquiry:manage'))")
    @Operation(summary = "Admit a student; the admission number is generated server-side")
    public ResponseEntity<StudentDetail> admit(@Valid @RequestBody StudentRequest request,
                                               @RequestParam(required = false) UUID enquiryId) {
        StudentDetail created = enquiryId == null
                ? studentService.admit(request)
                : enquiryService.admit(enquiryId, request);
        return ResponseEntity.created(URI.create("/api/v1/students/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('student:update')")
    @Operation(summary = "Update a student")
    public ResponseEntity<StudentDetail> update(@PathVariable UUID id,
                                                @Valid @RequestBody StudentRequest request) {
        return ResponseEntity.ok(studentService.update(id, request));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('student:update')")
    @Operation(summary = "Change a student's status (graduate, transfer, withdraw)")
    public ResponseEntity<StudentDetail> changeStatus(
            @PathVariable UUID id, @Valid @RequestBody UpdateStudentStatusRequest request) {
        return ResponseEntity.ok(studentService.changeStatus(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('student:delete')")
    @Operation(summary = "Archive a student (soft delete; history is preserved)")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        studentService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(path = "/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('student:update')")
    @Operation(summary = "Upload a student's photo (PNG, JPEG or WebP, up to 2 MB)")
    public ResponseEntity<StudentDetail> uploadPhoto(@PathVariable UUID id,
                                                     @RequestParam("file") MultipartFile file) throws IOException {
        return ResponseEntity.ok(studentService.uploadPhoto(id, file.getBytes()));
    }

    /** Staff only for now; the parent portal will get its own, child-checked route. */
    @GetMapping("/{id}/photo")
    @PreAuthorize("hasAuthority('student:read')")
    @Operation(summary = "A student's photo")
    public ResponseEntity<byte[]> photo(@PathVariable UUID id) {
        return studentService.photo(id)
                .map(photo -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(photo.contentType()))
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePrivate())
                        .header("X-Content-Type-Options", "nosniff")
                        .body(photo.content()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}/photo")
    @PreAuthorize("hasAuthority('student:update')")
    @Operation(summary = "Remove a student's photo")
    public ResponseEntity<StudentDetail> removePhoto(@PathVariable UUID id) {
        return ResponseEntity.ok(studentService.removePhoto(id));
    }

    @PostMapping("/{id}/guardians")
    @PreAuthorize("hasAuthority('student:update')")
    @Operation(summary = "Attach a guardian, reusing an existing record if the phone matches")
    public ResponseEntity<StudentDetail> addGuardian(@PathVariable UUID id,
                                                     @Valid @RequestBody GuardianRequest request) {
        return ResponseEntity.ok(studentService.addGuardian(id, request));
    }

    @DeleteMapping("/{id}/guardians/{guardianId}")
    @PreAuthorize("hasAuthority('student:update')")
    @Operation(summary = "Unlink a guardian from this student")
    public ResponseEntity<StudentDetail> removeGuardian(@PathVariable UUID id,
                                                        @PathVariable UUID guardianId) {
        return ResponseEntity.ok(studentService.removeGuardian(id, guardianId));
    }

    /**
     * Builds a Pageable from request parameters, refusing anything unsafe.
     *
     * <p>The sort field is checked against an allow-list. Passing a raw client
     * string into a Sort lets a caller order by any mapped property, which
     * leaks information (ordering by a field reveals its relative values) and
     * can be used to probe the schema.
     */
    private Pageable pageable(int page, int size, String sort) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.clamp(size, 1, MAX_PAGE_SIZE);

        String[] parts = sort.split(",", 2);
        String field = parts[0].trim();
        if (!SORTABLE_FIELDS.contains(field)) {
            field = "lastName";
        }
        Sort.Direction direction = parts.length > 1 && parts[1].trim().equalsIgnoreCase("desc")
                ? Sort.Direction.DESC
                : Sort.Direction.ASC;

        // The id last: two students with the same name or birthday must not
        // swap places between pages, or one is shown twice and one never.
        Sort order = switch (field) {
            case "name" -> Sort.by(direction, "firstName", "lastName");
            case "class" -> Sort.unsorted();
            default -> Sort.by(direction, field);
        };
        return PageRequest.of(safePage, safeSize, order.and(Sort.by("id")));
    }
}
