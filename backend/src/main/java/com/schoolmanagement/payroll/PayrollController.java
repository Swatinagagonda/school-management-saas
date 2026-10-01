package com.schoolmanagement.payroll;

import com.schoolmanagement.payroll.dto.CancelSlipRequest;
import com.schoolmanagement.payroll.dto.CreateSlipRequest;
import com.schoolmanagement.payroll.dto.GenerateSalaryResult;
import com.schoolmanagement.payroll.dto.PayPeriodRequest;
import com.schoolmanagement.payroll.dto.PaySlipRequest;
import com.schoolmanagement.payroll.dto.PayrollSettingsRequest;
import com.schoolmanagement.payroll.dto.PayrollSettingsResponse;
import com.schoolmanagement.payroll.dto.SalaryMonth;
import com.schoolmanagement.payroll.dto.SalarySlipResponse;
import com.schoolmanagement.payroll.dto.SalarySlipSheet;
import com.schoolmanagement.payroll.dto.SlipLineRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Staff salaries. Only payroll permissions reach any of it: a teacher sees
 * nobody's pay, including through a slip.
 */
@RestController
@RequestMapping("/api/v1/payroll")
@Tag(name = "Payroll", description = "Monthly salary slips worked out from staff attendance")
public class PayrollController {

    private final PayrollService service;

    public PayrollController(PayrollService service) {
        this.service = service;
    }

    @GetMapping("/settings")
    @PreAuthorize("hasAuthority('payroll:read')")
    @Operation(summary = "How attendance turns into pay")
    public ResponseEntity<PayrollSettingsResponse> settings() {
        return ResponseEntity.ok(service.settings());
    }

    @PutMapping("/settings")
    @PreAuthorize("hasAuthority('payroll:manage')")
    @Operation(summary = "Change what a day's pay is, and whether late arrivals cost pay")
    public ResponseEntity<PayrollSettingsResponse> updateSettings(@Valid @RequestBody PayrollSettingsRequest request) {
        return ResponseEntity.ok(service.updateSettings(request));
    }

    @GetMapping("/months/{period}")
    @PreAuthorize("hasAuthority('payroll:read')")
    @Operation(summary = "Every salary slip for a month, with totals")
    public ResponseEntity<SalaryMonth> month(
            @PathVariable String period) {
        return ResponseEntity.ok(service.month(period));
    }

    @PostMapping("/generate")
    @PreAuthorize("hasAuthority('payroll:manage')")
    @Operation(summary = "Draft slips for everyone on the payroll; drafts are worked out again, issued slips kept")
    public ResponseEntity<GenerateSalaryResult> generate(@Valid @RequestBody PayPeriodRequest request) {
        return ResponseEntity.ok(service.generate(request.period()));
    }

    @PostMapping("/issue-all")
    @PreAuthorize("hasAuthority('payroll:manage')")
    @Operation(summary = "Issue every draft slip for a month")
    public ResponseEntity<SalaryMonth> issueAll(@Valid @RequestBody PayPeriodRequest request) {
        return ResponseEntity.ok(service.issueAll(request.period()));
    }

    @PostMapping("/slips")
    @PreAuthorize("hasAuthority('payroll:manage')")
    @Operation(summary = "One person's slip for a month, such as someone who left during it")
    public ResponseEntity<SalarySlipResponse> generateOne(@Valid @RequestBody CreateSlipRequest request) {
        return ResponseEntity.ok(service.generateOne(request));
    }

    @GetMapping("/slips/{id}")
    @PreAuthorize("hasAuthority('payroll:read')")
    @Operation(summary = "One salary slip")
    public ResponseEntity<SalarySlipResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(service.get(id));
    }

    @DeleteMapping("/slips/{id}")
    @PreAuthorize("hasAuthority('payroll:manage')")
    @Operation(summary = "Delete a draft slip")
    public ResponseEntity<Void> deleteDraft(@PathVariable UUID id) {
        service.deleteDraft(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/slips/{id}/lines")
    @PreAuthorize("hasAuthority('payroll:manage')")
    @Operation(summary = "Add a bonus or a deduction to a draft slip")
    public ResponseEntity<SalarySlipResponse> addLine(@PathVariable UUID id,
                                                      @Valid @RequestBody SlipLineRequest request) {
        return ResponseEntity.ok(service.addLine(id, request));
    }

    @DeleteMapping("/slips/{id}/lines/{lineId}")
    @PreAuthorize("hasAuthority('payroll:manage')")
    @Operation(summary = "Remove a bonus or a deduction from a draft slip")
    public ResponseEntity<SalarySlipResponse> removeLine(@PathVariable UUID id, @PathVariable UUID lineId) {
        return ResponseEntity.ok(service.removeLine(id, lineId));
    }

    @PostMapping("/slips/{id}/loans/{loanId}/skip")
    @PreAuthorize("hasAuthority('payroll:manage')")
    @Operation(summary = "Do not deduct a loan from this draft slip; generating again keeps it skipped")
    public ResponseEntity<SalarySlipResponse> skipLoan(@PathVariable UUID id, @PathVariable UUID loanId) {
        return ResponseEntity.ok(service.skipLoan(id, loanId));
    }

    @DeleteMapping("/slips/{id}/loans/{loanId}/skip")
    @PreAuthorize("hasAuthority('payroll:manage')")
    @Operation(summary = "Deduct a skipped loan from this draft slip after all")
    public ResponseEntity<SalarySlipResponse> unskipLoan(@PathVariable UUID id, @PathVariable UUID loanId) {
        return ResponseEntity.ok(service.unskipLoan(id, loanId));
    }

    @PostMapping("/slips/{id}/issue")
    @PreAuthorize("hasAuthority('payroll:manage')")
    @Operation(summary = "Lock a draft slip's figures")
    public ResponseEntity<SalarySlipResponse> issue(@PathVariable UUID id) {
        return ResponseEntity.ok(service.issue(id));
    }

    @PostMapping("/slips/{id}/pay")
    @PreAuthorize("hasAuthority('payroll:manage')")
    @Operation(summary = "Record an issued slip as paid; the payment is added to expenses")
    public ResponseEntity<SalarySlipResponse> pay(@PathVariable UUID id, @Valid @RequestBody PaySlipRequest request) {
        return ResponseEntity.ok(service.pay(id, request));
    }

    @PostMapping("/slips/{id}/cancel")
    @PreAuthorize("hasAuthority('payroll:manage')")
    @Operation(summary = "Cancel an issued slip, keeping it with the reason")
    public ResponseEntity<SalarySlipResponse> cancel(@PathVariable UUID id,
                                                     @Valid @RequestBody CancelSlipRequest request) {
        return ResponseEntity.ok(service.cancel(id, request.reason()));
    }

    @GetMapping("/slips/{id}/print")
    @PreAuthorize("hasAuthority('payroll:read')")
    @Operation(summary = "One slip, ready to print")
    public ResponseEntity<SalarySlipSheet> print(@PathVariable UUID id) {
        return ResponseEntity.ok(service.print(id));
    }

    @GetMapping("/months/{period}/print")
    @PreAuthorize("hasAuthority('payroll:read')")
    @Operation(summary = "Every issued and paid slip for a month, ready to print")
    public ResponseEntity<SalarySlipSheet> printMonth(
            @PathVariable String period) {
        return ResponseEntity.ok(service.printMonth(period));
    }
}
