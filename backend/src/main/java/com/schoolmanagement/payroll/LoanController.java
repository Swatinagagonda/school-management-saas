package com.schoolmanagement.payroll;

import com.schoolmanagement.payroll.dto.ApproveLoanRequest;
import com.schoolmanagement.payroll.dto.CreateLoanRequest;
import com.schoolmanagement.payroll.dto.LoanDecisionRequest;
import com.schoolmanagement.payroll.dto.LoanDetail;
import com.schoolmanagement.payroll.dto.LoanReceiptPrint;
import com.schoolmanagement.payroll.dto.LoanRepaymentRequest;
import com.schoolmanagement.payroll.dto.LoanRepaymentResponse;
import com.schoolmanagement.payroll.dto.LoanResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Staff loans. Recording a request and repayments needs payroll:manage;
 * approving or rejecting needs loan:approve, which only school admins have.
 */
@RestController
@RequestMapping("/api/v1/payroll/loans")
@Tag(name = "Staff loans", description = "Interest-free advances to staff, repaid from salary")
public class LoanController {

    private final LoanService service;

    public LoanController(LoanService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('payroll:read')")
    @Operation(summary = "Staff loans, newest first, optionally of one status")
    public ResponseEntity<List<LoanResponse>> list(@RequestParam(required = false) StaffLoanStatus status) {
        return ResponseEntity.ok(service.list(status));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('payroll:read')")
    @Operation(summary = "A loan with every repayment and the months skipped")
    public ResponseEntity<LoanDetail> get(@PathVariable UUID id) {
        return ResponseEntity.ok(service.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('payroll:manage')")
    @Operation(summary = "Record a loan request, to be approved by a school admin")
    public ResponseEntity<LoanResponse> request(@Valid @RequestBody CreateLoanRequest request) {
        return ResponseEntity.ok(service.request(request));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('loan:approve')")
    @Operation(summary = "Approve a loan and record how the money was handed over")
    public ResponseEntity<LoanResponse> approve(@PathVariable UUID id, @Valid @RequestBody ApproveLoanRequest request) {
        return ResponseEntity.ok(service.approve(id, request));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAuthority('loan:approve')")
    @Operation(summary = "Reject a loan request, with the reason")
    public ResponseEntity<LoanResponse> reject(@PathVariable UUID id, @Valid @RequestBody LoanDecisionRequest request) {
        return ResponseEntity.ok(service.reject(id, request.reason()));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('payroll:manage')")
    @Operation(summary = "Withdraw a loan request before a decision")
    public ResponseEntity<LoanResponse> cancel(@PathVariable UUID id, @Valid @RequestBody LoanDecisionRequest request) {
        return ResponseEntity.ok(service.cancel(id, request.reason()));
    }

    @PostMapping("/{id}/repayments")
    @PreAuthorize("hasAuthority('payroll:manage')")
    @Operation(summary = "Record money paid back by hand, outside salary; returns its receipt number")
    public ResponseEntity<LoanRepaymentResponse> repay(@PathVariable UUID id, @Valid @RequestBody LoanRepaymentRequest request) {
        return ResponseEntity.ok(service.repay(id, request));
    }

    @GetMapping("/repayments/{repaymentId}/receipt")
    @PreAuthorize("hasAuthority('payroll:read')")
    @Operation(summary = "A repayment's receipt, ready to print")
    public ResponseEntity<LoanReceiptPrint> receipt(@PathVariable UUID repaymentId) {
        return ResponseEntity.ok(service.receipt(repaymentId));
    }
}
