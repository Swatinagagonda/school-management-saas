package com.schoolmanagement.people.document;

import com.schoolmanagement.people.document.dto.DocumentDtos.DocumentOrderRequest;
import com.schoolmanagement.people.document.dto.DocumentDtos.DocumentTypeRequest;
import com.schoolmanagement.people.document.dto.DocumentDtos.DocumentTypeResponse;
import com.schoolmanagement.people.document.dto.DocumentDtos.ReceiveDocumentRequest;
import com.schoolmanagement.people.document.dto.DocumentDtos.ReturnDocumentRequest;
import com.schoolmanagement.people.document.dto.DocumentDtos.StudentDocumentResponse;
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

import java.util.List;
import java.util.UUID;

/**
 * Documents received. The list is the school's (Settings, {@code school:configure}); a student's documents
 * are read with {@code student:read} and recorded with {@code student:update}, like the rest of their record.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Documents received", description = "The school's document list, and what each student handed in")
public class DocumentController {

    private final DocumentService service;
    private final DocumentsProofService proofs;
    private final StaffDocumentService staffDocuments;

    public DocumentController(DocumentService service, DocumentsProofService proofs, StaffDocumentService staffDocuments) {
        this.service = service;
        this.proofs = proofs;
        this.staffDocuments = staffDocuments;
    }

    // =====================================================================
    // A staff member's documents (owner, 2026-11-07): the admin and principal only
    // =====================================================================

    @GetMapping("/staff/{staffId}/documents")
    @PreAuthorize("hasAuthority('staff_document:manage')")
    @Operation(summary = "A staff member's documents: received, not received yet, or returned")
    public ResponseEntity<List<StudentDocumentResponse>> forStaff(@PathVariable UUID staffId) {
        return ResponseEntity.ok(staffDocuments.forStaff(staffId));
    }

    @PostMapping("/staff/{staffId}/documents/{typeId}/receive")
    @PreAuthorize("hasAuthority('staff_document:manage')")
    @Operation(summary = "Record a staff member's document as received: the day, and original or copy")
    public ResponseEntity<List<StudentDocumentResponse>> receiveForStaff(@PathVariable UUID staffId, @PathVariable UUID typeId,
                                                                         @Valid @RequestBody ReceiveDocumentRequest request) {
        return ResponseEntity.ok(staffDocuments.receive(staffId, typeId, request));
    }

    @PostMapping("/staff/{staffId}/documents/{typeId}/return")
    @PreAuthorize("hasAuthority('staff_document:manage')")
    @Operation(summary = "Record a staff member's original as returned")
    public ResponseEntity<List<StudentDocumentResponse>> returnForStaff(@PathVariable UUID staffId, @PathVariable UUID typeId,
                                                                        @RequestBody(required = false) ReturnDocumentRequest request) {
        return ResponseEntity.ok(staffDocuments.markReturned(staffId, typeId, request == null ? null : request.returnedOn()));
    }

    @GetMapping("/staff/{staffId}/documents/proof")
    @PreAuthorize("hasAuthority('staff_document:manage')")
    @Operation(summary = "A staff member's document receipt, as a PDF")
    public ResponseEntity<byte[]> staffProof(@PathVariable UUID staffId) {
        StaffDocumentService.ProofFile file = staffDocuments.proof(staffId);
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.APPLICATION_PDF)
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        org.springframework.http.ContentDisposition.attachment().filename(file.fileName()).build().toString())
                .cacheControl(org.springframework.http.CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(file.pdf());
    }

    @GetMapping("/document-types")
    @PreAuthorize("#audience == null || #audience.name() == 'STUDENT' ? hasAuthority('student:read')"
            + " : hasAnyAuthority('staff_document:manage', 'school:configure')")
    @Operation(summary = "The school's list of documents it collects, in order: the students' (default) or the staff's")
    public ResponseEntity<List<DocumentTypeResponse>> list(
            @org.springframework.web.bind.annotation.RequestParam(required = false) DocumentAudience audience) {
        return ResponseEntity.ok(service.list(audience == null ? DocumentAudience.STUDENT : audience));
    }

    @PostMapping("/document-types")
    @PreAuthorize("hasAuthority('school:configure')")
    @Operation(summary = "Add a document to the school's list")
    public ResponseEntity<DocumentTypeResponse> add(@Valid @RequestBody DocumentTypeRequest request,
            @org.springframework.web.bind.annotation.RequestParam(required = false) DocumentAudience audience) {
        return ResponseEntity.ok(service.add(request.name(), audience == null ? DocumentAudience.STUDENT : audience));
    }

    @PutMapping("/document-types/order")
    @PreAuthorize("hasAuthority('school:configure')")
    @Operation(summary = "Put the school's document list in a new order")
    public ResponseEntity<List<DocumentTypeResponse>> reorder(@Valid @RequestBody DocumentOrderRequest request,
            @org.springframework.web.bind.annotation.RequestParam(required = false) DocumentAudience audience) {
        return ResponseEntity.ok(service.reorder(request.ids(), audience == null ? DocumentAudience.STUDENT : audience));
    }

    @PutMapping("/document-types/{id}")
    @PreAuthorize("hasAuthority('school:configure')")
    @Operation(summary = "Rename a document on the school's list")
    public ResponseEntity<DocumentTypeResponse> rename(@PathVariable UUID id, @Valid @RequestBody DocumentTypeRequest request) {
        return ResponseEntity.ok(service.rename(id, request.name()));
    }

    @DeleteMapping("/document-types/{id}")
    @PreAuthorize("hasAuthority('school:configure')")
    @Operation(summary = "Take a document off the list; kept if a student's record has it")
    public ResponseEntity<Void> remove(@PathVariable UUID id) {
        service.remove(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/students/{studentId}/documents")
    @PreAuthorize("hasAuthority('student:read')")
    @Operation(summary = "A student's documents: received, not received yet, or returned")
    public ResponseEntity<List<StudentDocumentResponse>> forStudent(@PathVariable UUID studentId) {
        return ResponseEntity.ok(service.forStudent(studentId));
    }

    /** The family's proof of what was received, as a PDF (owner, 2026-11-06); once one document is in. */
    @GetMapping("/students/{studentId}/documents/proof")
    @PreAuthorize("hasAuthority('student:read')")
    @Operation(summary = "Documents received, as a PDF for the family: received, returned, or not received yet")
    public ResponseEntity<byte[]> proof(@PathVariable UUID studentId) {
        DocumentsProofService.ProofFile file = proofs.proof(studentId);
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.APPLICATION_PDF)
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        org.springframework.http.ContentDisposition.attachment().filename(file.fileName()).build().toString())
                // A child's details: never kept by a shared cache.
                .cacheControl(org.springframework.http.CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(file.pdf());
    }

    @PostMapping("/students/{studentId}/documents/{typeId}/receive")
    @PreAuthorize("hasAuthority('student:update')")
    @Operation(summary = "Record a document as received: the day, and original or copy")
    public ResponseEntity<List<StudentDocumentResponse>> receive(@PathVariable UUID studentId, @PathVariable UUID typeId,
                                                                 @Valid @RequestBody ReceiveDocumentRequest request) {
        return ResponseEntity.ok(service.receive(studentId, typeId, request));
    }

    @PostMapping("/students/{studentId}/documents/{typeId}/return")
    @PreAuthorize("hasAuthority('student:update')")
    @Operation(summary = "Record an original as returned to the family")
    public ResponseEntity<List<StudentDocumentResponse>> markReturned(@PathVariable UUID studentId, @PathVariable UUID typeId,
                                                                      @RequestBody(required = false) ReturnDocumentRequest request) {
        return ResponseEntity.ok(service.markReturned(studentId, typeId, request == null ? null : request.returnedOn()));
    }
}
