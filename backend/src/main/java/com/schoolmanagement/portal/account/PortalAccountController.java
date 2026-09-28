package com.schoolmanagement.portal.account;

import com.schoolmanagement.iam.password.TemporaryPasswordRequest;
import com.schoolmanagement.portal.account.dto.CreateParentAccountRequest;
import com.schoolmanagement.portal.account.dto.CreateStudentAccountRequest;
import com.schoolmanagement.portal.account.dto.PortalAccessRequest;
import com.schoolmanagement.portal.account.dto.PortalAccountView;
import com.schoolmanagement.portal.account.dto.PortalAccountsResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * The school's administration of portal logins.
 *
 * <p>Every endpoint requires {@code portal:manage}, which V14 grants to
 * {@code SCHOOL_ADMIN} alone. A parent or student account holds no permission
 * that reaches here. Every rule is in {@link PortalAccountService}.
 */
@RestController
@RequestMapping("/api/v1/portal-accounts")
@Tag(name = "Portal accounts", description = "Parent and student logins, and per-child portal access")
public class PortalAccountController {

    private final PortalAccountService service;

    public PortalAccountController(PortalAccountService service) {
        this.service = service;
    }

    @GetMapping("/students/{studentId}")
    @PreAuthorize("hasAuthority('portal:manage')")
    @Operation(summary = "Portal status of a student and each of their guardians")
    public ResponseEntity<PortalAccountsResponse> forStudent(@PathVariable UUID studentId) {
        return ResponseEntity.ok(service.forStudent(studentId));
    }

    @PostMapping("/guardians/{guardianId}")
    @PreAuthorize("hasAuthority('portal:manage')")
    @Operation(summary = "Give a guardian a portal login, or share their existing staff login; "
            + "no child is made visible by this")
    public ResponseEntity<PortalAccountView> createParentAccount(
            @PathVariable UUID guardianId, @Valid @RequestBody CreateParentAccountRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createParentAccount(guardianId, request));
    }

    @PostMapping("/students/{studentId}")
    @PreAuthorize("hasAuthority('portal:manage')")
    @Operation(summary = "Give a current student a portal login")
    public ResponseEntity<PortalAccountView> createStudentAccount(
            @PathVariable UUID studentId, @Valid @RequestBody CreateStudentAccountRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createStudentAccount(studentId, request));
    }

    @PutMapping("/links/{studentId}/{guardianId}")
    @PreAuthorize("hasAuthority('portal:manage')")
    @Operation(summary = "Allow or stop one guardian seeing one child in the portal")
    public ResponseEntity<PortalAccountsResponse> setPortalAccess(
            @PathVariable UUID studentId, @PathVariable UUID guardianId,
            @Valid @RequestBody PortalAccessRequest request) {
        return ResponseEntity.ok(service.setPortalAccess(studentId, guardianId, request.portalAccess()));
    }

    @PostMapping("/guardians/{guardianId}/revoke")
    @PreAuthorize("hasAuthority('portal:manage')")
    @Operation(summary = "Revoke a guardian's portal login; a shared staff login keeps its staff access")
    public ResponseEntity<PortalAccountView> revokeGuardian(@PathVariable UUID guardianId) {
        return ResponseEntity.ok(service.revokeGuardian(guardianId));
    }

    @PostMapping("/guardians/{guardianId}/reinstate")
    @PreAuthorize("hasAuthority('portal:manage')")
    @Operation(summary = "Restore a revoked guardian login")
    public ResponseEntity<PortalAccountView> reinstateGuardian(@PathVariable UUID guardianId) {
        return ResponseEntity.ok(service.reinstateGuardian(guardianId));
    }

    @PostMapping("/students/{studentId}/revoke")
    @PreAuthorize("hasAuthority('portal:manage')")
    @Operation(summary = "Revoke a student's portal login")
    public ResponseEntity<PortalAccountView> revokeStudent(@PathVariable UUID studentId) {
        return ResponseEntity.ok(service.revokeStudent(studentId));
    }

    @PostMapping("/guardians/{guardianId}/reset-password")
    @PreAuthorize("hasAuthority('portal:manage')")
    @Operation(summary = "Give a guardian's login a temporary password they must change at next sign-in")
    public ResponseEntity<Void> resetGuardianPassword(@PathVariable UUID guardianId,
                                                      @Valid @RequestBody TemporaryPasswordRequest request) {
        service.resetGuardianPassword(guardianId, request.temporaryPassword());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/students/{studentId}/reset-password")
    @PreAuthorize("hasAuthority('portal:manage')")
    @Operation(summary = "Give a student's login a temporary password they must change at next sign-in")
    public ResponseEntity<Void> resetStudentPassword(@PathVariable UUID studentId,
                                                     @Valid @RequestBody TemporaryPasswordRequest request) {
        service.resetStudentPassword(studentId, request.temporaryPassword());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/students/{studentId}/reinstate")
    @PreAuthorize("hasAuthority('portal:manage')")
    @Operation(summary = "Restore a revoked student login, while the student is at the school")
    public ResponseEntity<PortalAccountView> reinstateStudent(@PathVariable UUID studentId) {
        return ResponseEntity.ok(service.reinstateStudent(studentId));
    }
}
