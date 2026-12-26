package com.schoolmanagement.finance;

import com.schoolmanagement.finance.daycash.DayCash;
import com.schoolmanagement.finance.daycash.DayCashService;

import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.finance.dto.CollectionSummary;
import com.schoolmanagement.finance.dto.DailyCollectionSheet;
import com.schoolmanagement.finance.dto.ReceiptPrint;
import com.schoolmanagement.finance.dto.DefaulterReport;
import com.schoolmanagement.finance.dto.ExpenseRequest;
import com.schoolmanagement.finance.dto.ExpenseResponse;
import com.schoolmanagement.finance.dto.PaymentResponse;
import com.schoolmanagement.finance.dto.RecordPaymentRequest;
import com.schoolmanagement.finance.dto.ReversePaymentRequest;
import com.schoolmanagement.people.enrollment.ClassScope;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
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

import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * The counter: taking money, undoing it, recording what went out, and the two
 * reports a school runs on all of it.
 *
 * <p>{@code fee:collect} takes payments -- the front desk needs it all day.
 * Reversing requires {@code fee:reverse}, which the ACCOUNTANT role does NOT
 * hold: undoing a receipt a parent is holding is an administrator's act, not a
 * clerk's, and the seeded roles already draw that line.
 */
@RestController
@RequestMapping("/api/v1/finance")
@Tag(name = "Finance", description = "Payments, receipts, expenses and reports")
public class PaymentController {

    private static final int MAX_PAGE_SIZE = 100;

    private final PaymentService paymentService;
    private final ExpenseService expenseService;
    private final FinanceReportService reportService;
    private final FeePrintService printService;
    private final DayCashService dayCashService;
    private final PayAheadService payAhead;

    public PaymentController(PaymentService paymentService,
                             ExpenseService expenseService,
                             FinanceReportService reportService,
                             FeePrintService printService,
                             DayCashService dayCashService,
                             PayAheadService payAhead) {
        this.payAhead = payAhead;
        this.paymentService = paymentService;
        this.expenseService = expenseService;
        this.reportService = reportService;
        this.printService = printService;
        this.dayCashService = dayCashService;
    }

    // -------------------------------------------------------------- payments

    @PostMapping("/payments")
    @PreAuthorize("hasAuthority('fee:collect')")
    @Operation(summary = "Record a payment; omit allocations to settle oldest invoices first")
    public ResponseEntity<PaymentResponse> record(
            @Valid @RequestBody RecordPaymentRequest request) {

        PaymentResponse created = paymentService.record(request);
        return ResponseEntity.created(URI.create("/api/v1/finance/payments/" + created.id()))
                .body(created);
    }

    /**
     * Paying ahead (owner, 2026-12-26): the term, the school year, or more than is due now. Bills ahead are made
     * only by those who make bills, so both permissions are needed.
     */
    @GetMapping("/payments/ahead/preview")
    @PreAuthorize("hasAuthority('fee:collect') and hasAuthority('fee:generate')")
    @Operation(summary = "What paying ahead would cover; nothing is saved")
    public ResponseEntity<com.schoolmanagement.finance.dto.PayAheadPreview> payAheadPreview(
            @RequestParam java.util.UUID studentId,
            @RequestParam(required = false) String until,
            @RequestParam(required = false) java.math.BigDecimal amount) {
        return ResponseEntity.ok(payAhead.preview(studentId, until, amount));
    }

    @PostMapping("/payments/ahead")
    @PreAuthorize("hasAuthority('fee:collect') and hasAuthority('fee:generate')")
    @Operation(summary = "Make the bills ahead, then record the payment against them; all or nothing")
    public ResponseEntity<PaymentResponse> recordAhead(
            @Valid @RequestBody RecordPaymentRequest request,
            @RequestParam(required = false) String until) {
        PaymentResponse created = payAhead.record(request, until);
        return ResponseEntity.created(URI.create("/api/v1/finance/payments/" + created.id())).body(created);
    }

    @PostMapping("/payments/{id}/reverse")
    @PreAuthorize("hasAuthority('fee:reverse')")
    @Operation(summary = "Reverse a payment with a compensating entry; nothing is deleted")
    public ResponseEntity<PaymentResponse> reverse(
            @PathVariable UUID id, @Valid @RequestBody ReversePaymentRequest request) {
        return ResponseEntity.ok(paymentService.reverse(id, request));
    }

    @GetMapping("/payments")
    @PreAuthorize("hasAuthority('invoice:read')")
    @Operation(summary = "Payments, newest first")
    public ResponseEntity<PageResponse<PaymentResponse>> listPayments(
            @RequestParam(required = false) UUID campusId,
            @RequestParam(required = false) UUID classId,
            @RequestParam(required = false) UUID sectionId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(paymentService.list(
                new ClassScope(campusId, classId, sectionId), from, to, pageable(page, size)));
    }

    @GetMapping("/payments/{id}")
    @PreAuthorize("hasAuthority('invoice:read')")
    @Operation(summary = "One receipt with its allocation breakdown")
    public ResponseEntity<PaymentResponse> getPayment(@PathVariable UUID id) {
        return ResponseEntity.ok(paymentService.get(id));
    }

    @GetMapping("/payments/{id}/receipt")
    @PreAuthorize("hasAuthority('invoice:read')")
    @Operation(summary = "One receipt laid out for printing, with the amount in words")
    public ResponseEntity<ReceiptPrint> receipt(@PathVariable UUID id) {
        return ResponseEntity.ok(printService.receipt(id));
    }

    @GetMapping("/collections/daily")
    @PreAuthorize("hasAuthority('invoice:read')")
    @Operation(summary = "One day's receipts totalled by collector and by method; defaults to today")
    public ResponseEntity<DailyCollectionSheet> dailyCollections(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) UUID campusId,
            @RequestParam(required = false) UUID classId,
            @RequestParam(required = false) UUID sectionId) {
        return ResponseEntity.ok(paymentService.dailySheet(
                date, new ClassScope(campusId, classId, sectionId)));
    }

    @GetMapping("/collections/daily/cash")
    @PreAuthorize("hasAuthority('report:financial')")
    @Operation(summary = "One day's expenses and each person's cash to hand over; defaults to today")
    public ResponseEntity<DayCash> dayCash(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) UUID campusId) {
        return ResponseEntity.ok(dayCashService.forDay(date, campusId));
    }

    @GetMapping("/payments/students/{studentId}")
    @PreAuthorize("hasAuthority('invoice:read')")
    @Operation(summary = "Every payment by one student")
    public ResponseEntity<List<PaymentResponse>> studentPayments(@PathVariable UUID studentId) {
        return ResponseEntity.ok(paymentService.forStudent(studentId));
    }

    // -------------------------------------------------------------- expenses

    @GetMapping("/expenses")
    @PreAuthorize("hasAuthority('expense:manage')")
    @Operation(summary = "Expenses, newest first")
    public ResponseEntity<PageResponse<ExpenseResponse>> listExpenses(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(expenseService.list(pageable(page, size)));
    }

    @PostMapping("/expenses")
    @PreAuthorize("hasAuthority('expense:manage')")
    @Operation(summary = "Record an expense")
    public ResponseEntity<ExpenseResponse> recordExpense(
            @Valid @RequestBody ExpenseRequest request) {

        ExpenseResponse created = expenseService.record(request);
        return ResponseEntity.created(URI.create("/api/v1/finance/expenses/" + created.id()))
                .body(created);
    }

    @PutMapping("/expenses/{id}")
    @PreAuthorize("hasAuthority('expense:manage')")
    @Operation(summary = "Update an expense")
    public ResponseEntity<ExpenseResponse> updateExpense(
            @PathVariable UUID id, @Valid @RequestBody ExpenseRequest request) {
        return ResponseEntity.ok(expenseService.update(id, request));
    }

    @DeleteMapping("/expenses/{id}")
    @PreAuthorize("hasAuthority('expense:manage')")
    @Operation(summary = "Remove an expense")
    public ResponseEntity<Void> deleteExpense(@PathVariable UUID id) {
        expenseService.delete(id);
        return ResponseEntity.noContent().build();
    }

    // --------------------------------------------------------------- reports

    @GetMapping("/defaulters")
    @PreAuthorize("hasAuthority('report:financial')")
    @Operation(summary = "Overdue families with ageing buckets (FEE-14)")
    public ResponseEntity<DefaulterReport> defaulters(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf,
            @RequestParam(required = false) UUID campusId,
            @RequestParam(required = false) UUID classId,
            @RequestParam(required = false) UUID sectionId) {
        return ResponseEntity.ok(reportService.defaulters(asOf, new ClassScope(campusId, classId, sectionId)));
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAnyAuthority('report:financial', 'dashboard:finance')")
    @Operation(summary = "Billed, collected, outstanding and spent over a range")
    public ResponseEntity<CollectionSummary> summary(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(reportService.collections(from, to));
    }

    private Pageable pageable(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
    }
}
