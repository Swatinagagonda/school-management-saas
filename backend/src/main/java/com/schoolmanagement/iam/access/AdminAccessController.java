package com.schoolmanagement.iam.access;

import com.schoolmanagement.iam.access.AdminAccessService.AdminView;
import com.schoolmanagement.iam.access.AdminAccounts.NewAdmin;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Admin access (owner, 2026-11-30): the principal chooses which features each school admin may use, adds admins and
 * switches their sign-in on or off (2026-12-01). Needs the existing role:manage, which the principal holds and the
 * school admin does not.
 */
@RestController
@RequestMapping("/api/v1/admin-access")
@PreAuthorize("hasAuthority('role:manage')")
@Tag(name = "Admin access", description = "The school's admins: which features each may use, and their sign-in")
public class AdminAccessController {

    public record Switch(String id, String label, String description) {
    }

    /**
     * A heading and the switches under it. {@code choice}: shown as one dropdown (Dashboard details), where at most
     * one is on and none on is the first option, "No money figures".
     */
    public record SwitchGroup(String id, String label, boolean choice, List<Switch> switches) {
    }

    /** A campus for "Admin of". */
    public record CampusChoice(UUID id, String name) {
    }

    /** Students and staff with no campus: a branch admin does not see them (warned when one is chosen). */
    public record NoCampus(long students, long staff) {
    }

    /**
     * The admins, and the switches to show: the page's whole content. {@code campuses}: the open campuses for "Admin
     * of" (shown only when there is more than one); {@code wholeSchool}: the switches a branch admin cannot have.
     */
    public record AdminAccessPage(List<AdminView> admins, List<SwitchGroup> groups, List<CampusChoice> campuses,
                                  List<String> wholeSchool, NoCampus noCampus) {
    }

    /** {@code campusId}: "Admin of" one campus; null is All campuses. */
    public record ChangeRequest(@NotNull List<String> features, UUID campusId) {
    }

    public record SignInRequest(@NotNull Boolean on) {
    }

    public record AddRequest(
            @NotBlank(message = "First name is required") @Size(max = 80) String firstName,
            @Size(max = 80) String lastName,
            @NotBlank(message = "Email is required") @Email(message = "Enter a valid email address") @Size(max = 255) String email,
            @Size(max = 30) String phone,
            @NotBlank(message = "A password is required")
            @Size(min = 10, max = 200, message = "Password must be at least 10 characters") String password,
            /** "Admin of" one campus; null is All campuses. */
            UUID campusId) {

        public NewAdmin toNewAdmin() {
            return new NewAdmin(firstName.strip(), lastName == null ? "" : lastName.strip(), email.strip(), phone, password,
                    campusId);
        }
    }

    private final AdminAccessService service;
    private final AdminAccounts accounts;

    public AdminAccessController(AdminAccessService service, AdminAccounts accounts) {
        this.service = service;
        this.accounts = accounts;
    }

    @GetMapping
    @Operation(summary = "The school's admin accounts with what is switched on for each, and the switches")
    public AdminAccessPage page() {
        return service.page();
    }

    @PutMapping("/{adminId}")
    @Operation(summary = "Switch features on or off for one admin, and set which campus they are admin of")
    public AdminView change(@PathVariable UUID adminId, @Valid @RequestBody ChangeRequest request) {
        return service.change(adminId, AdminAccessService.parse(request.features()), request.campusId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a school admin: sign-in off and nothing extra switched on until the principal chooses")
    public AdminView add(@Valid @RequestBody AddRequest request) {
        return accounts.add(request.toNewAdmin());
    }

    @PostMapping(path = "/{adminId}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Set an admin's photo (PNG, JPEG or WebP, up to 2 MB)")
    public AdminView uploadPhoto(@PathVariable UUID adminId, @RequestParam("file") MultipartFile file) throws IOException {
        return accounts.uploadPhoto(adminId, file.getBytes());
    }

    @GetMapping("/{adminId}/photo")
    @Operation(summary = "An admin's photo")
    public ResponseEntity<byte[]> photo(@PathVariable UUID adminId) {
        return photoResponse(accounts.photo(adminId));
    }

    /** A photo as an answer, or not found; the Super Admin's side uses it too. */
    public static ResponseEntity<byte[]> photoResponse(Optional<AdminAccounts.Photo> photo) {
        return photo
                .map(p -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(p.contentType()))
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePrivate())
                        .header("X-Content-Type-Options", "nosniff")
                        .body(p.content()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/{adminId}/password")
    @Operation(summary = "Give an admin a new password they must change at their next sign-in; they are signed out")
    public AdminView resetPassword(@PathVariable UUID adminId,
                                   @Valid @RequestBody com.schoolmanagement.iam.password.TemporaryPasswordRequest request) {
        return accounts.resetPassword(adminId, request.temporaryPassword());
    }

    @PutMapping("/{adminId}/sign-in")
    @Operation(summary = "Switch an admin's sign-in on or off; off signs them out straight away")
    public AdminView signIn(@PathVariable UUID adminId, @Valid @RequestBody SignInRequest request) {
        return accounts.signIn(adminId, request.on());
    }
}
