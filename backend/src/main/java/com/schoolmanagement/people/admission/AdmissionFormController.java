package com.schoolmanagement.people.admission;

import com.schoolmanagement.people.admission.dto.AdmissionFormPrint;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * A student's admission form, ready to print, and the admission receipt as a
 * PDF for the family. Whoever may read the student may have either.
 */
@RestController
@RequestMapping("/api/v1/students")
@Tag(name = "Admission form", description = "A student's admission form, ready to print, and the admission receipt")
public class AdmissionFormController {

    private final AdmissionFormService service;
    private final AdmissionReceiptService receipts;
    private final AdmissionFormPdfService formPdfs;

    public AdmissionFormController(AdmissionFormService service, AdmissionReceiptService receipts,
                                   AdmissionFormPdfService formPdfs) {
        this.service = service;
        this.receipts = receipts;
        this.formPdfs = formPdfs;
    }

    @GetMapping("/{id}/admission-form")
    @PreAuthorize("hasAuthority('student:read')")
    @Operation(summary = "Everything the printed admission form shows, with the school's header")
    public ResponseEntity<AdmissionFormPrint> print(@PathVariable UUID id) {
        return ResponseEntity.ok(service.print(id));
    }

    /** The admission form as a PDF, named with the student's name and admission number (owner, 2026-11-06). */
    @GetMapping("/{id}/admission-form.pdf")
    @PreAuthorize("hasAuthority('student:read')")
    @Operation(summary = "The admission form as a PDF: Admission-Form-<name>-<admission no.>.pdf")
    public ResponseEntity<byte[]> formPdf(@PathVariable UUID id) {
        AdmissionFormPdfService.FormFile file = formPdfs.form(id);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.fileName()).build().toString())
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(file.pdf());
    }

    @GetMapping("/{id}/admission-receipt")
    @PreAuthorize("hasAuthority('student:read')")
    @Operation(summary = "The admission receipt for the family, as a PDF")
    public ResponseEntity<byte[]> receipt(@PathVariable UUID id) {
        AdmissionReceiptService.ReceiptFile file = receipts.receipt(id);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.fileName()).build().toString())
                // A child's details: never kept by a shared cache.
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(file.pdf());
    }
}
