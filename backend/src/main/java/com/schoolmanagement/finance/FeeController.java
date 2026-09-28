package com.schoolmanagement.finance;

import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.finance.dto.ConcessionRequest;
import com.schoolmanagement.finance.dto.ConcessionResponse;
import com.schoolmanagement.finance.dto.FeeHeadRequest;
import com.schoolmanagement.finance.dto.FeeHeadResponse;
import com.schoolmanagement.finance.dto.FeeStructureRequest;
import com.schoolmanagement.finance.dto.FeeStructureResponse;
import com.schoolmanagement.finance.dto.GenerateInvoicesRequest;
import com.schoolmanagement.finance.dto.GenerateInvoicesResponse;
import com.schoolmanagement.finance.dto.InvoiceResponse;
import com.schoolmanagement.finance.dto.InvoiceSummary;
import com.schoolmanagement.people.enrollment.ClassScope;
import com.schoolmanagement.finance.dto.VoidInvoiceRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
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

    public FeeController(FeeSetupService setupService, InvoiceService invoiceService) {
        this.setupService = setupService;
        this.invoiceService = invoiceService;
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

    @DeleteMapping("/concessions/{id}")
    @PreAuthorize("hasAuthority('fee:waive')")
    @Operation(summary = "Revoke a concession; issued invoices keep their discount")
    public ResponseEntity<Void> revokeConcession(@PathVariable UUID id) {
        setupService.revokeConcession(id);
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

    @PostMapping("/invoices/{id}/void")
    @PreAuthorize("hasAuthority('invoice:void')")
    @Operation(summary = "Void an invoice; refused if any payment has been received against it")
    public ResponseEntity<InvoiceResponse> voidInvoice(
            @PathVariable UUID id, @Valid @RequestBody VoidInvoiceRequest request) {
        return ResponseEntity.ok(invoiceService.voidInvoice(id, request));
    }

    @PostMapping("/invoices/refresh-overdue")
    @PreAuthorize("hasAuthority('fee:manage')")
    @Operation(summary = "Move past-due invoices to OVERDUE")
    public ResponseEntity<Integer> refreshOverdue() {
        return ResponseEntity.ok(invoiceService.refreshOverdueStatuses());
    }

    /** Hard cap on page size: a performance control and a bulk-extraction control. */
    private Pageable pageable(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
    }
}
