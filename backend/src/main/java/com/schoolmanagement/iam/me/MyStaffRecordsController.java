package com.schoolmanagement.iam.me;

import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.payroll.PayrollService;
import com.schoolmanagement.payroll.dto.SalarySlipResponse;
import com.schoolmanagement.payroll.dto.SalarySlipSheet;
import com.schoolmanagement.people.idcard.IdCardService;
import com.schoolmanagement.people.idcard.IdCardService.IdCardFile;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * A staff member's own salary slips and ID card (owner, 2026-11-18).
 *
 * <p>Always the signed-in person's own staff record, found from their
 * account: there is no staff id to pass, so nobody can ask for someone
 * else's. Only issued and paid slips; drafts and cancelled ones stay with the
 * office. Someone with no staff record (a parent, a student, the Super Admin)
 * gets "not found".
 */
@RestController
@RequestMapping("/api/v1/me")
@Tag(name = "Me", description = "The signed-in person's own things")
public class MyStaffRecordsController {

    private final StaffRepository staff;
    private final PayrollService payroll;
    private final IdCardService idCards;

    public MyStaffRecordsController(StaffRepository staff, PayrollService payroll, IdCardService idCards) {
        this.staff = staff;
        this.payroll = payroll;
        this.idCards = idCards;
    }

    @GetMapping("/salary-slips")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "My own issued and paid salary slips, newest first")
    // A transaction, so the school is set for the database and its row-level lock shows this school's rows.
    @Transactional(readOnly = true)
    public ResponseEntity<List<SalarySlipResponse>> mySalarySlips(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(payroll.mySlips(me(principal).getId()));
    }

    @GetMapping("/salary-slips/{id}/print")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "One of my own salary slips, ready to print")
    // A transaction, so the school is set for the database and its row-level lock shows this school's rows.
    @Transactional(readOnly = true)
    public ResponseEntity<SalarySlipSheet> printMySalarySlip(@AuthenticationPrincipal UserPrincipal principal,
                                                            @PathVariable UUID id) {
        return ResponseEntity.ok(payroll.printMine(id, me(principal).getId()));
    }

    @GetMapping("/id-card")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "My own staff ID card (PDF)")
    // A transaction, so the school is set for the database and its row-level lock shows this school's rows.
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> myIdCard(@AuthenticationPrincipal UserPrincipal principal) {
        IdCardFile file = idCards.forStaffMember(me(principal).getUuid());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.fileName()).build().toString())
                // A staff photo: never kept by a shared cache.
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(file.pdf());
    }

    /** The caller's own staff record, or "not found" for anyone who has none. */
    private Staff me(UserPrincipal principal) {
        if (principal == null || !TenantContext.isSet()) {
            throw ResourceNotFoundException.of("Staff member", "me");
        }
        return staff.findByUserId(principal.getId())
                .filter(member -> !member.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Staff member", "me"));
    }
}
