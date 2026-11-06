package com.schoolmanagement.people.staff;

import com.schoolmanagement.people.staff.dto.CheckinCard;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.time.Duration;
import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.iam.password.TemporaryPasswordRequest;
import com.schoolmanagement.people.staff.dto.ChangeLoginRoleRequest;
import com.schoolmanagement.people.staff.dto.GrantableRoleResponse;
import com.schoolmanagement.people.staff.dto.StaffDetail;
import com.schoolmanagement.people.staff.dto.StaffRequest;
import com.schoolmanagement.people.staff.dto.StaffSummary;
import com.schoolmanagement.people.staff.dto.UpdateStaffStatusRequest;
import com.schoolmanagement.people.student.Gender;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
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

import java.net.URI;
import java.util.List;
import java.util.UUID;

/**
 * Staff of the caller's school.
 *
 * <p>No school id parameter anywhere, and no ownership check in any method:
 * the tenant comes from the verified token, Hibernate filters every query by
 * it, and a PostgreSQL policy enforces the same rule independently.
 */
@RestController
@RequestMapping("/api/v1/staff")
@Tag(name = "Staff", description = "Teachers and other employees of your school")
public class StaffController {

    /**
     * Hard cap on page size. A security control as much as a performance one:
     * without it, {@code size=1000000} is both a denial of service and a bulk
     * extraction tool for personal data.
     */
    private static final int MAX_PAGE_SIZE = 100;

    private static final List<String> SORTABLE_FIELDS =
            List.of("firstName", "lastName", "employeeNumber", "joiningDate", "designation", "createdAt");

    private final StaffService staffService;
    private final StaffLoginRoleService loginRoleService;
    private final JoiningFormService joiningForms;

    public StaffController(StaffService staffService, StaffLoginRoleService loginRoleService, JoiningFormService joiningForms) {
        this.joiningForms = joiningForms;
        this.staffService = staffService;
        this.loginRoleService = loginRoleService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('staff:read')")
    @Operation(summary = "Search staff with paging, sorting and filters")
    public ResponseEntity<PageResponse<StaffSummary>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) StaffType type,
            @RequestParam(required = false) StaffStatus status,
            @RequestParam(required = false) Gender gender,
            @RequestParam(required = false) UUID campusId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "lastName,asc") String sort) {

        return ResponseEntity.ok(staffService.search(
                search, type, status, gender, campusId, pageable(page, size, sort)));
    }

    /**
     * Teachers who can be given a class.
     *
     * <p>A separate endpoint rather than a filter on the list, because the
     * academics module needs the full set for a picker, not a page of it.
     */
    @GetMapping("/teachers")
    @PreAuthorize("hasAuthority('staff:read')")
    @Operation(summary = "Active teaching staff, for class and subject assignment")
    public ResponseEntity<List<StaffSummary>> teachers() {
        return ResponseEntity.ok(staffService.listAvailableTeachers());
    }

    /** Before "/{id}", so "checkin-cards" is never read as an id. */
    @GetMapping("/checkin-cards")
    @PreAuthorize("hasAuthority('staff:update')")
    @Operation(summary = "ID cards with their QR codes for every active staff member, for printing")
    public ResponseEntity<List<CheckinCard>> checkinCards() {
        return ResponseEntity.ok(staffService.activeCards());
    }

    @GetMapping("/{id}/checkin-card")
    @PreAuthorize("hasAuthority('staff:update')")
    @Operation(summary = "One staff member's ID card and its QR code")
    public ResponseEntity<CheckinCard> checkinCard(@PathVariable UUID id) {
        return ResponseEntity.ok(staffService.card(id));
    }

    @PostMapping(path = "/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('staff:update')")
    @Operation(summary = "Upload a staff member's photo (PNG, JPEG or WebP, up to 2 MB)")
    public ResponseEntity<StaffDetail> uploadPhoto(@PathVariable UUID id,
                                                   @RequestParam("file") MultipartFile file) throws IOException {
        return ResponseEntity.ok(staffService.uploadPhoto(id, file.getBytes()));
    }

    /**
     * Readable with staff:read or staff_attendance:mark: the scan screen shows
     * the photo so the person scanning can see the card is in the right hands.
     * And with payroll:read, for the photo on a salary slip.
     */
    @GetMapping("/{id}/photo")
    @PreAuthorize("hasAnyAuthority('staff:read', 'staff_attendance:mark', 'payroll:read')")
    @Operation(summary = "A staff member's photo")
    public ResponseEntity<byte[]> photo(@PathVariable UUID id) {
        return staffService.photo(id)
                .map(photo -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(photo.contentType()))
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePrivate())
                        .header("X-Content-Type-Options", "nosniff")
                        .body(photo.content()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}/photo")
    @PreAuthorize("hasAuthority('staff:update')")
    @Operation(summary = "Remove a staff member's photo")
    public ResponseEntity<StaffDetail> removePhoto(@PathVariable UUID id) {
        return ResponseEntity.ok(staffService.removePhoto(id));
    }

    /** The joining form as a PDF, named with the person's name and employee number (owner, 2026-11-07). */
    @GetMapping("/{id}/joining-form.pdf")
    @PreAuthorize("hasAuthority('staff:read')")
    @Operation(summary = "The joining form as a PDF: Joining-Form-<name>-<employee no.>.pdf")
    public ResponseEntity<byte[]> joiningForm(@PathVariable UUID id) {
        JoiningFormService.FormFile file = joiningForms.form(id);
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.APPLICATION_PDF)
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        org.springframework.http.ContentDisposition.attachment().filename(file.fileName()).build().toString())
                .cacheControl(org.springframework.http.CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(file.pdf());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('staff:read')")
    @Operation(summary = "Fetch one staff member of your school")
    public ResponseEntity<StaffDetail> get(@PathVariable UUID id) {
        return ResponseEntity.ok(staffService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('staff:create')")
    @Operation(summary = "Hire a staff member; the employee number is generated server-side")
    public ResponseEntity<StaffDetail> hire(@Valid @RequestBody StaffRequest request) {
        StaffDetail created = staffService.hire(request);
        return ResponseEntity.created(URI.create("/api/v1/staff/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('staff:update')")
    @Operation(summary = "Update a staff member")
    public ResponseEntity<StaffDetail> update(@PathVariable UUID id,
                                              @Valid @RequestBody StaffRequest request) {
        return ResponseEntity.ok(staffService.update(id, request));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('staff:update')")
    @Operation(summary = "Change employment status; a departure also suspends their login")
    public ResponseEntity<StaffDetail> changeStatus(
            @PathVariable UUID id, @Valid @RequestBody UpdateStaffStatusRequest request) {
        return ResponseEntity.ok(staffService.changeStatus(id, request));
    }

    /** For the role dropdowns: hiring with a login, and changing a login's role. */
    @GetMapping("/grantable-roles")
    @PreAuthorize("hasAuthority('staff:create') or hasAuthority('user:manage')")
    @Operation(summary = "The roles a staff member's sign-in may be given")
    public ResponseEntity<List<GrantableRoleResponse>> grantableRoles() {
        return ResponseEntity.ok(loginRoleService.grantableRoles());
    }

    /**
     * Admin only (user:manage). Not your own; never the school's last admin
     * who can sign in; written to the audit log; the person is signed out.
     */
    @PutMapping("/{id}/login-role")
    @PreAuthorize("hasAuthority('user:manage')")
    @Operation(summary = "Change a staff member's sign-in role")
    public ResponseEntity<StaffDetail> changeLoginRole(@PathVariable UUID id,
                                                       @Valid @RequestBody ChangeLoginRoleRequest request) {
        return ResponseEntity.ok(loginRoleService.changeRole(id, request.roleCode()));
    }

    @PostMapping("/{id}/reset-password")
    @PreAuthorize("hasAuthority('user:manage')")
    @Operation(summary = "Give a staff member's login a temporary password they must change at next sign-in")
    public ResponseEntity<Void> resetPassword(@PathVariable UUID id,
                                              @Valid @RequestBody TemporaryPasswordRequest request) {
        staffService.resetLoginPassword(id, request.temporaryPassword());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('staff:delete')")
    @Operation(summary = "Archive a staff member (soft delete; history is preserved)")
    public ResponseEntity<Void> archive(@PathVariable UUID id) {
        staffService.archive(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Builds a Pageable, refusing anything unsafe.
     *
     * <p>The sort field is checked against an allow-list: passing a raw client
     * string lets a caller order by any mapped property, including salary,
     * which leaks its relative values even when the field itself is hidden.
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

        return PageRequest.of(safePage, safeSize, Sort.by(direction, field));
    }
}
