package com.schoolmanagement.finance;

import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.finance.dto.BillingMonth;
import com.schoolmanagement.finance.dto.ConcessionRequest;
import com.schoolmanagement.finance.dto.ConcessionResponse;
import com.schoolmanagement.finance.dto.FeeHeadRequest;
import com.schoolmanagement.finance.dto.FeeSettingsRequest;
import com.schoolmanagement.finance.dto.FeeSettingsResponse;
import com.schoolmanagement.finance.dto.VoucherSheet;
import com.schoolmanagement.finance.dto.WaiveFineRequest;
import com.schoolmanagement.finance.dto.FeeHeadResponse;
import com.schoolmanagement.finance.dto.FeeStructureRequest;
import com.schoolmanagement.finance.dto.FeeStructureResponse;
import com.schoolmanagement.finance.dto.GenerateInvoicesRequest;
import com.schoolmanagement.finance.dto.GenerateInvoicesResponse;
import com.schoolmanagement.finance.dto.FirstBillPreview;
import com.schoolmanagement.finance.dto.FirstMonthCheck;
import com.schoolmanagement.finance.dto.InvoiceResponse;
import com.schoolmanagement.finance.dto.InvoiceSummary;
import com.schoolmanagement.people.enrollment.ClassScope;
import com.schoolmanagement.finance.dto.VoidInvoiceRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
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
import java.util.List;
import java.util.UUID;

/**
 * Fee configuration and invoicing.
 *
 * <p>No school id parameter anywhere: the tenant comes from the verified
 * token, Hibernate filters every query by it, and a PostgreSQL policy enforces
 * the same rule independently.
 *
 * <p>Permissions separate three different jobs. {@code fee:manage} configures
 * what the school charges -- an administrator's decision. {@code fee:generate}
 * runs billing, which is a periodic act with real consequences for parents.
 * {@code invoice:read} merely looks, and is held by the accountant and the
 * front desk. Voiding needs {@code invoice:void}, which the ACCOUNTANT role
 * deliberately does not hold -- cancelling a bill is an administrator's call.
 */
@RestController
@RequestMapping("/api/v1/fees")
@Tag(name = "Fees", description = "Fee heads, structures, concessions and invoices")
public class FeeController {

    private static final int MAX_PAGE_SIZE = 100;

    private final FeeSetupService setupService;
    private final InvoiceService invoiceService;
    private final LateFeeService lateFeeService;
    private final FeePrintService printService;

    public FeeController(FeeSetupService setupService, InvoiceService invoiceService,
                         LateFeeService lateFeeService, FeePrintService printService) {
        this.setupService = setupService;
        this.invoiceService = invoiceService;
        this.lateFeeService = lateFeeService;
        this.printService = printService;
    }

    // --------------------------------------------------------------- settings

    @GetMapping("/settings")
    @PreAuthorize("hasAuthority('invoice:read')")
    @Operation(summary = "The late-fee rule and the bank details printed on vouchers")
    public ResponseEntity<FeeSettingsResponse> settings() {
        return ResponseEntity.ok(lateFeeService.settings());
    }

    @PutMapping("/settings")
    @PreAuthorize("hasAuthority('fee:manage')")
    @Operation(summary = "Save the fee settings; unpaid late invoices are re-fined at once")
    public ResponseEntity<FeeSettingsResponse> updateSettings(
            @Valid @RequestBody FeeSettingsRequest request) {
        return ResponseEntity.ok(lateFeeService.updateSettings(request));
    }

    // ------------------------------------------------------------- fee heads

    @GetMapping("/heads")
    @PreAuthorize("hasAuthority('invoice:read')")
    @Operation(summary = "All fee heads the school charges")
    public ResponseEntity<List<FeeHeadResponse>> listHeads() {
        return ResponseEntity.ok(setupService.listHeads());
    }

    @PostMapping("/heads")
    @PreAuthorize("hasAuthority('fee:manage')")
    @Operation(summary = "Create a fee head; the code is normalised to uppercase")
    public ResponseEntity<FeeHeadResponse> createHead(@Valid @RequestBody FeeHeadRequest request) {
        FeeHeadResponse created = setupService.createHead(request);
        return ResponseEntity.created(URI.create("/api/v1/fees/heads/" + created.id()))
                .body(created);
    }

    @PutMapping("/heads/{id}")
    @PreAuthorize("hasAuthority('fee:manage')")
    @Operation(summary = "Update a fee head")
    public ResponseEntity<FeeHeadResponse> updateHead(@PathVariable UUID id,
                                                      @Valid @RequestBody FeeHeadRequest request) {
        return ResponseEntity.ok(setupService.updateHead(id, request));
    }

    @DeleteMapping("/heads/{id}")
    @PreAuthorize("hasAuthority('fee:manage')")
    @Operation(summary = "Archive a fee head; issued invoices keep what they charged")
    public ResponseEntity<Void> deleteHead(@PathVariable UUID id) {
        setupService.deleteHead(id);
        return ResponseEntity.noContent().build();
    }

    // -------------------------------------------------------- fee structures

    @GetMapping("/structures")
    @PreAuthorize("hasAuthority('invoice:read')")
    @Operation(summary = "Fee structures for the current session")
    public ResponseEntity<List<FeeStructureResponse>> listStructures() {
        return ResponseEntity.ok(setupService.listStructures());
    }

    @GetMapping("/structures/last-year")
    @PreAuthorize("hasAuthority('invoice:read')")
    @Operation(summary = "Last school year's class fee lists, and how many could be copied into this one")
    public ResponseEntity<com.schoolmanagement.finance.dto.LastYearFees> lastYearFees() {
        return ResponseEntity.ok(setupService.lastYear());
    }

    @PostMapping("/structures/copy-last-year")
    @PreAuthorize("hasAuthority('fee:manage')")
    @Operation(summary = "Copy last school year's class fee lists into this one, for classes without fees yet")
    public ResponseEntity<com.schoolmanagement.finance.dto.CopyResult> copyLastYear() {
        return ResponseEntity.ok(setupService.copyFromLastYear());
    }

    @PostMapping("/structures")
    @PreAuthorize("hasAuthority('fee:manage')")
    @Operation(summary = "Define what a class pays this session")
    public ResponseEntity<FeeStructureResponse> createStructure(
            @Valid @RequestBody FeeStructureRequest request) {

        FeeStructureResponse created = setupService.createStructure(request);
        return ResponseEntity.created(URI.create("/api/v1/fees/structures/" + created.id()))
                .body(created);
    }

    @PutMapping("/structures/{id}")
    @PreAuthorize("hasAuthority('fee:manage')")
    @Operation(summary = "Replace a structure's items")
    public ResponseEntity<FeeStructureResponse> updateStructure(
            @PathVariable UUID id, @Valid @RequestBody FeeStructureRequest request) {
        return ResponseEntity.ok(setupService.updateStructure(id, request));
    }

    @DeleteMapping("/structures/{id}")
    @PreAuthorize("hasAuthority('fee:manage')")
    @Operation(summary = "Deactivate a structure; it stops being used for new invoices")
    public ResponseEntity<Void> deactivateStructure(@PathVariable UUID id) {
        setupService.deactivateStructure(id);
        return ResponseEntity.noContent().build();
    }

    // ----------------------------------------------------------- concessions

    @GetMapping("/concessions/students/{studentId}")
    @PreAuthorize("hasAuthority('invoice:read')")
    @Operation(summary = "Concessions granted to one student this session")
    public ResponseEntity<List<ConcessionResponse>> concessions(@PathVariable UUID studentId) {
        return ResponseEntity.ok(setupService.listConcessionsFor(studentId));
    }

    @PostMapping("/concessions")
    @PreAuthorize("hasAuthority('fee:waive')")
    @Operation(summary = "Grant a concession; a reason is required and recorded")
    public ResponseEntity<ConcessionResponse> grantConcession(
            @Valid @RequestBody ConcessionRequest request) {
        return ResponseEntity.ok(setupService.grantConcession(request));
    }

    @GetMapping("/concessions")
    @PreAuthorize("hasAuthority('invoice:read')")
    @Operation(summary = "Every discount this school year, with the total taken off bills so far")
    public ResponseEntity<com.schoolmanagement.finance.dto.ConcessionList> allConcessions() {
        return ResponseEntity.ok(setupService.allConcessions());
    }

    @DeleteMapping("/concessions/{id}")
    @PreAuthorize("hasAuthority('fee:waive')")
    @Operation(summary = "Revoke a concession; issued invoices keep their discount")
    public ResponseEntity<Void> revokeConcession(@PathVariable UUID id,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String reason) {
        // The reason is checked by the service, so a missing one gets a plain answer, not a bare 400.
        setupService.revokeConcession(id, reason);
        return ResponseEntity.noContent().build();
    }

    // -------------------------------------------------------------- invoices

    @PostMapping("/invoices/generate")
    @PreAuthorize("hasAuthority('fee:generate')")
    @Operation(summary = "Generate invoices for a billing period; re-running is safe (FEE-5)")
    public ResponseEntity<GenerateInvoicesResponse> generate(
            @Valid @RequestBody GenerateInvoicesRequest request) {
        return ResponseEntity.ok(invoiceService.generate(request));
    }

    @GetMapping("/invoices/billing-check")
    @PreAuthorize("hasAuthority('fee:generate')")
    @Operation(summary = "Last month and this month: fees due in the fee setup, and whether bills were made")
    public ResponseEntity<List<BillingMonth>> billingCheck() {
        return ResponseEntity.ok(invoiceService.billingCheck());
    }

    @GetMapping("/invoices/first-month-check")
    @PreAuthorize("hasAuthority('invoice:read')")
    @Operation(summary = "Whether the year's one-time and annual items were billed with the first month")
    public ResponseEntity<FirstMonthCheck> firstMonthCheck() {
        return ResponseEntity.ok(invoiceService.firstMonthCheck());
    }

    @GetMapping("/invoices")
    @PreAuthorize("hasAuthority('invoice:read')")
    @Operation(summary = "Invoices, newest first")
    public ResponseEntity<PageResponse<InvoiceSummary>> listInvoices(
            @RequestParam(required = false) UUID campusId,
            @RequestParam(required = false) UUID classId,
            @RequestParam(required = false) UUID sectionId,
            @RequestParam(required = false) InvoiceStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        return ResponseEntity.ok(invoiceService.list(
                new ClassScope(campusId, classId, sectionId), status, pageable(page, size)));
    }

    @GetMapping("/invoices/{id}")
    @PreAuthorize("hasAuthority('invoice:read')")
    @Operation(summary = "One invoice with its line items")
    public ResponseEntity<InvoiceResponse> getInvoice(@PathVariable UUID id) {
        return ResponseEntity.ok(invoiceService.get(id));
    }

    @GetMapping("/invoices/students/{studentId}")
    @PreAuthorize("hasAuthority('invoice:read')")
    @Operation(summary = "Every invoice for one student")
    public ResponseEntity<List<InvoiceSummary>> studentInvoices(@PathVariable UUID studentId) {
        return ResponseEntity.ok(invoiceService.forStudent(studentId));
    }

    @PostMapping("/invoices/students/{studentId}/next-bill")
    @PreAuthorize("hasAuthority('fee:generate')")
    @Operation(summary = "Pay next bill early: make this one student's next fee bill now")
    public ResponseEntity<GenerateInvoicesResponse> nextBill(@PathVariable UUID studentId) {
        return ResponseEntity.ok(invoiceService.generateNext(studentId));
    }

    @GetMapping("/invoices/students/{studentId}/summary")
    @PreAuthorize("hasAnyAuthority('invoice:read', 'fee:collect')")
    @Operation(summary = "The family's fee picture at the counter: plan, year totals, paid and owed")
    public ResponseEntity<com.schoolmanagement.finance.dto.StudentFeeSummary> studentFeeSummary(@PathVariable UUID studentId) {
        return ResponseEntity.ok(invoiceService.feeSummary(studentId));
    }

    /**
     * A new student's first bill, from the class's fee list as it stands: whoever makes the monthly bills, or
     * whoever collects fees (owner, 2026-12-07: in a village school one admin admits and collects, and "Collect
     * fees" must be enough; changing the fee list stays with Fee setup).
     */
    static final String FIRST_BILL = "hasAnyAuthority('fee:generate', 'fee:collect')";

    @GetMapping("/invoices/students/{studentId}/first-bill")
    @PreAuthorize(FIRST_BILL)
    @Operation(summary = "Admission: what a new student's first fee bill holds this month, or the bill already made")
    public ResponseEntity<FirstBillPreview> firstBillPreview(@PathVariable UUID studentId) {
        return ResponseEntity.ok(invoiceService.firstBillPreview(studentId));
    }

    @PostMapping("/invoices/students/{studentId}/first-bill")
    @PreAuthorize(FIRST_BILL)
    @Operation(summary = "Admission: make a new student's first fee bill from the class's fee list; never twice")
    public ResponseEntity<InvoiceResponse> billFirst(@PathVariable UUID studentId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(invoiceService.billFirst(studentId));
    }

    @PostMapping("/invoices/{id}/void")
    @PreAuthorize("hasAuthority('invoice:void')")
    @Operation(summary = "Void an invoice; refused if any payment has been received against it")
    public ResponseEntity<InvoiceResponse> voidInvoice(
            @PathVariable UUID id, @Valid @RequestBody VoidInvoiceRequest request) {
        return ResponseEntity.ok(invoiceService.voidInvoice(id, request));
    }

    @PostMapping("/invoices/{id}/waive-fine")
    @PreAuthorize("hasAuthority('fee:waive')")
    @Operation(summary = "Clear one invoice's late fee for good; a reason is required and recorded")
    public ResponseEntity<InvoiceResponse> waiveFine(
            @PathVariable UUID id, @Valid @RequestBody WaiveFineRequest request) {
        return ResponseEntity.ok(lateFeeService.waive(id, request));
    }

    @GetMapping("/invoices/{id}/voucher")
    @PreAuthorize("hasAuthority('invoice:read')")
    @Operation(summary = "One invoice laid out for printing as a fee voucher")
    public ResponseEntity<VoucherSheet> voucher(@PathVariable UUID id) {
        return ResponseEntity.ok(printService.voucher(id));
    }

    @GetMapping("/vouchers")
    @PreAuthorize("hasAuthority('invoice:read')")
    @Operation(summary = "Unpaid vouchers for one billing period, for printing in bulk")
    public ResponseEntity<VoucherSheet> vouchers(
            @RequestParam String billingPeriod,
            @RequestParam(required = false) UUID campusId,
            @RequestParam(required = false) UUID classId,
            @RequestParam(required = false) UUID sectionId) {
        return ResponseEntity.ok(printService.vouchers(
                billingPeriod, new ClassScope(campusId, classId, sectionId)));
    }

    @PostMapping("/invoices/refresh-overdue")
    @PreAuthorize("hasAuthority('fee:manage')")
    @Operation(summary = "Apply the late-fee rule and move past-due invoices to OVERDUE")
    public ResponseEntity<Integer> refreshOverdue() {
        return ResponseEntity.ok(invoiceService.refreshOverdueStatuses());
    }

    /** Hard cap on page size: a performance control and a bulk-extraction control. */
    private Pageable pageable(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
    }
}
