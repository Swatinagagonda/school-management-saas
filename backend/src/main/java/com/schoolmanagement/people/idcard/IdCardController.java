package com.schoolmanagement.people.idcard;

import com.schoolmanagement.people.idcard.IdCardService.IdCardFile;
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
 * Student ID cards to download as a PDF. One child's card for anyone who can
 * see the student; a whole section's only for the office and the principal
 * (id_card:bulk, owner decision 2026-10-30).
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "ID cards", description = "Student ID cards as a PDF, ten to an A4 page")
public class IdCardController {

    private final IdCardService service;

    public IdCardController(IdCardService service) {
        this.service = service;
    }

    @GetMapping("/students/{id}/id-card")
    @PreAuthorize("hasAuthority('student:read')")
    @Operation(summary = "One student's ID card (PDF); only for a student studying here now")
    public ResponseEntity<byte[]> forStudent(@PathVariable UUID id) {
        return pdf(service.forStudent(id));
    }

    @GetMapping("/students/{id}/id-card/preview")
    @PreAuthorize("hasAuthority('student:read')")
    @Operation(summary = "A picture of one student's ID card, to look at before downloading or printing")
    public ResponseEntity<byte[]> previewForStudent(@PathVariable UUID id) {
        return png(service.previewForStudent(id), service.logoCheck());
    }

    @GetMapping("/academics/sections/{sectionId}/id-cards/preview")
    @PreAuthorize("hasAuthority('id_card:bulk')")
    @Operation(summary = "A picture of the first page of a section's ID cards; X-Cards and X-Pages give the totals")
    public ResponseEntity<byte[]> previewForSection(@PathVariable UUID sectionId) {
        return png(service.previewForSection(sectionId), service.logoCheck());
    }

    @GetMapping("/academics/sections/{sectionId}/id-cards")
    @PreAuthorize("hasAuthority('id_card:bulk')")
    @Operation(summary = "ID cards for everyone studying in a section (PDF)")
    public ResponseEntity<byte[]> forSection(@PathVariable UUID sectionId) {
        return pdf(service.forSection(sectionId));
    }

    /** X-Logo-Check: OK, MISSING or LOW_QUALITY, so whoever prints sees a logo problem first. */
    private static ResponseEntity<byte[]> png(IdCardService.IdCardPreviewImage preview, IdCardService.LogoCheck logo) {
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header("X-Cards", String.valueOf(preview.cards()))
                .header("X-Pages", String.valueOf(preview.pages()))
                .header("X-Logo-Check", logo.name())
                .body(preview.png());
    }

    private static ResponseEntity<byte[]> pdf(IdCardFile file) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.fileName()).build().toString())
                // Children's photos: never kept by a shared cache.
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(file.pdf());
    }
}
