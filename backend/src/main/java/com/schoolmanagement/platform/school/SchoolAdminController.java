package com.schoolmanagement.platform.school;

import com.schoolmanagement.platform.school.dto.SchoolResponse;
import com.schoolmanagement.platform.school.dto.UpdateSchoolRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;

/**
 * The caller's own school.
 *
 * <p>Mapped at {@code /settings/school} rather than {@code /schools/{id}}:
 * there is exactly one school a user can administer, and giving it an id
 * parameter would invite an ownership check that someone will forget.
 */
@RestController
@RequestMapping("/api/v1/settings/school")
@Tag(name = "School settings", description = "Profile and preferences of your school")
public class SchoolAdminController {

    private final SchoolAdminService schoolAdminService;

    public SchoolAdminController(SchoolAdminService schoolAdminService) {
        this.schoolAdminService = schoolAdminService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('school:read')")
    @Operation(summary = "Your school profile and settings")
    public ResponseEntity<SchoolResponse> get() {
        return ResponseEntity.ok(schoolAdminService.getCurrentSchool());
    }

    @PutMapping
    @PreAuthorize("hasAuthority('school:configure')")
    @Operation(summary = "Update your school profile and settings")
    public ResponseEntity<SchoolResponse> update(@Valid @RequestBody UpdateSchoolRequest request) {
        return ResponseEntity.ok(schoolAdminService.updateCurrentSchool(request));
    }

    @PostMapping(path = "/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('school:configure')")
    @Operation(summary = "Upload the school logo (PNG, JPEG or WebP, up to 2 MB)")
    public ResponseEntity<SchoolResponse> uploadLogo(@RequestParam("file") MultipartFile file) throws IOException {
        return ResponseEntity.ok(schoolAdminService.uploadLogo(file.getBytes()));
    }

    /**
     * The logo, for anyone signed in to this school -- it appears on screens
     * and printouts every role sees. Never public: the school comes from the
     * token, so there is no URL that serves another school's logo.
     */
    @GetMapping("/logo")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Your school's logo")
    public ResponseEntity<byte[]> logo() {
        return schoolAdminService.logo()
                .map(logo -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(logo.contentType()))
                        // Private: shared caches must not keep one school's file.
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePrivate())
                        .header("X-Content-Type-Options", "nosniff")
                        .body(logo.content()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @DeleteMapping("/logo")
    @PreAuthorize("hasAuthority('school:configure')")
    @Operation(summary = "Remove the school logo")
    public ResponseEntity<SchoolResponse> removeLogo() {
        return ResponseEntity.ok(schoolAdminService.removeLogo());
    }

    @PostMapping(path = "/signature", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('school:configure')")
    @Operation(summary = "Upload the principal's signature for ID cards (PNG, JPEG or WebP, up to 2 MB)")
    public ResponseEntity<SchoolResponse> uploadSignature(@RequestParam("file") MultipartFile file) throws IOException {
        return ResponseEntity.ok(schoolAdminService.uploadSignature(file.getBytes()));
    }

    /**
     * The signature, for the office's own preview only: unlike the logo, a
     * principal's signature is not handed to every signed-in screen. It
     * reaches everyone else printed on an ID card.
     */
    @GetMapping("/signature")
    @PreAuthorize("hasAuthority('school:configure')")
    @Operation(summary = "The principal's signature, for the school profile")
    public ResponseEntity<byte[]> signature() {
        return schoolAdminService.signature()
                .map(signature -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(signature.contentType()))
                        .cacheControl(CacheControl.noStore())
                        .header("X-Content-Type-Options", "nosniff")
                        .body(signature.content()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @DeleteMapping("/signature")
    @PreAuthorize("hasAuthority('school:configure')")
    @Operation(summary = "Remove the principal's signature")
    public ResponseEntity<SchoolResponse> removeSignature() {
        return ResponseEntity.ok(schoolAdminService.removeSignature());
    }
}
