package com.schoolmanagement.iam.me;

import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.people.staff.StaffService;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

/**
 * The signed-in person's own photo, for the top bar: their staff photo, or
 * a student's own. Only ever the caller's own -- there is no id to ask for
 * anyone else's. Not found when there is none.
 */
@RestController
@RequestMapping("/api/v1/me")
@Tag(name = "Me", description = "The signed-in person's own things")
public class MyPhotoController {

    private record Image(byte[] content, String contentType) {
    }

    private final StaffRepository staff;
    private final StaffService staffService;
    private final StudentRepository students;
    private final StudentService studentService;

    private final com.schoolmanagement.iam.user.UserRepository users;
    private final com.schoolmanagement.iam.access.AdminAccounts adminAccounts;

    public MyPhotoController(StaffRepository staff, StaffService staffService,
                             StudentRepository students, StudentService studentService,
                             com.schoolmanagement.iam.user.UserRepository users,
                             com.schoolmanagement.iam.access.AdminAccounts adminAccounts) {
        this.staff = staff;
        this.staffService = staffService;
        this.students = students;
        this.studentService = studentService;
        this.users = users;
        this.adminAccounts = adminAccounts;
    }

    @GetMapping("/photo")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "My own photo: my staff photo, or a student's own")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> photo(@AuthenticationPrincipal UserPrincipal principal) {
        Optional<Image> image = Optional.empty();
        // A platform operator belongs to no school, and has no photo here.
        if (principal != null && TenantContext.isSet()) {
            image = staff.findByUserId(principal.getId())
                    .flatMap(member -> staffService.photo(member.getUuid()))
                    .map(p -> new Image(p.content(), p.contentType()));
            if (image.isEmpty()) {
                image = students.findLiveByUserId(principal.getId())
                        .flatMap(student -> studentService.photo(student.getUuid()))
                        .map(p -> new Image(p.content(), p.contentType()));
            }
            if (image.isEmpty()) {
                // A school admin added under Admin access has no staff record: their account's own photo (V67).
                image = users.findById(principal.getId())
                        .flatMap(adminAccounts::photoOf)
                        .map(p -> new Image(p.content(), p.contentType()));
            }
        }
        return image
                .map(p -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(p.contentType()))
                        // No version to key a long cache on: checked again on each visit.
                        .cacheControl(CacheControl.noCache().cachePrivate())
                        .header("X-Content-Type-Options", "nosniff")
                        .body(p.content()))
                // No photo is the usual answer (parents, the Super Admin, the demo school's staff):
                // 204, not 404, so the browser logs no error on every page (2026-11-13).
                .orElseGet(() -> ResponseEntity.noContent().build());
    }
}
