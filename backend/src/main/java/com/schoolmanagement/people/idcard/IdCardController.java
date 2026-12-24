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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * ID cards to download as a PDF. One child's or one staff member's card for
 * anyone who can see them; a whole section's only for the office and the
 * principal (id_card:bulk, owner decision 2026-10-30), and all the staff's
 * only for those of them who also see staff -- not the clerk, who has no
 * access to staff records (V31).
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "ID cards", description = "Student and staff ID cards as a PDF, ten to an A4 page")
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
    public ResponseEntity<byte[]> previewForSection(@PathVariable UUID sectionId,
                                                    @RequestParam(required = false) String look,
                                                    @RequestParam(required = false) String validFor) {
        return png(service.previewForSection(sectionId, look, IdCardService.ValidFor.of(validFor)), service.logoCheck());
    }

    @GetMapping("/academics/sections/{sectionId}/id-cards")
    @PreAuthorize("hasAuthority('id_card:bulk')")
    @Operation(summary = "ID cards for everyone studying in a section (PDF)")
    public ResponseEntity<byte[]> forSection(@PathVariable UUID sectionId, @RequestParam(required = false) String look,
                                             @RequestParam(required = false) String validFor,
                                             @RequestParam(required = false) String output) {
        return pdf(service.forSection(sectionId, look, IdCardService.ValidFor.of(validFor), IdCardService.Output.of(output)));
    }

    /** "Check before printing" (owner, 2026-12-11): cards missing a photo or a detail, or with a name that shrinks. */
    @GetMapping("/academics/sections/{sectionId}/id-cards/check")
    @PreAuthorize("hasAuthority('id_card:bulk')")
    @Operation(summary = "Before printing a section's cards: who has no photo, a missing detail, or a name that shrinks")
    public java.util.List<IdCardService.CardCheck> checkSection(@PathVariable UUID sectionId,
                                                                @RequestParam(required = false) String look) {
        return service.checkSection(sectionId, look);
    }

    @GetMapping("/staff/id-cards/check")
    @PreAuthorize("hasAuthority('staff:read') and hasAuthority('id_card:bulk')")
    @Operation(summary = "Before printing all staff cards: who has no photo, a missing detail, or a name that shrinks")
    public java.util.List<IdCardService.CardCheck> checkAllStaff(@RequestParam(required = false) String look) {
        return service.checkAllStaff(look);
    }

    /** "Print the whole school" (owner, 2026-12-11): every student's card, class by class, in one file. */
    @GetMapping("/id-cards/whole-school")
    @PreAuthorize("hasAuthority('id_card:bulk')")
    @Operation(summary = "ID cards for every student studying this session, class by class (PDF or zip)")
    public ResponseEntity<byte[]> forWholeSchool(@RequestParam(required = false) String look,
                                                 @RequestParam(required = false) String validFor,
                                                 @RequestParam(required = false) String output) {
        return pdf(service.forWholeSchool(look, IdCardService.ValidFor.of(validFor), IdCardService.Output.of(output)));
    }

    @GetMapping("/id-cards/whole-school/preview")
    @PreAuthorize("hasAuthority('id_card:bulk')")
    @Operation(summary = "A picture of the first sheet of the whole school's cards; X-Cards and X-Pages give the totals")
    public ResponseEntity<byte[]> previewForWholeSchool(@RequestParam(required = false) String look,
                                                        @RequestParam(required = false) String validFor) {
        return png(service.previewForWholeSchool(look, IdCardService.ValidFor.of(validFor)), service.logoCheck());
    }

    /** "Ready to print?" (owner, 2026-12-11): who still has no photo. */
    @GetMapping("/id-cards/readiness")
    @PreAuthorize("hasAuthority('id_card:bulk')")
    @Operation(summary = "How many students and staff have no photo yet, before printing")
    public IdCardService.Readiness readiness() {
        return service.readiness();
    }

    @GetMapping("/id-cards/looks/preview")
    @PreAuthorize("hasAuthority('id_card:bulk') and (#kind != 'STAFF' or hasAuthority('staff:read'))")
    @Operation(summary = "A made-up sample card's front in a design, for the Print tab: a ready-made design or a card style")
    public ResponseEntity<byte[]> previewLook(@org.springframework.web.bind.annotation.RequestParam String kind,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String look) {
        BuiltInDesigns.Kind which = "STAFF".equals(kind) ? BuiltInDesigns.Kind.STAFF : BuiltInDesigns.Kind.STUDENT;
        return png(service.previewLook(which, look), service.logoCheck());
    }

    @GetMapping("/id-cards/looks")
    @PreAuthorize("hasAuthority('id_card:bulk')")
    @Operation(summary = "The looks that print for student and staff cards unless another is picked when printing")
    public IdCardService.SavedLooks savedLooks() {
        return service.savedLooks();
    }

    /** Before "/staff/{id}/...", though Spring prefers the literal path anyway. */
    @GetMapping("/staff/id-cards/preview")
    @PreAuthorize("hasAuthority('staff:read') and hasAuthority('id_card:bulk')")
    @Operation(summary = "A picture of the first page of all the staff's ID cards; X-Cards and X-Pages give the totals")
    public ResponseEntity<byte[]> previewForAllStaff(@RequestParam(required = false) String look,
                                                     @RequestParam(required = false) String validFor) {
        return png(service.previewForAllStaff(look, IdCardService.ValidFor.of(validFor)), service.logoCheck());
    }

    @GetMapping("/staff/id-cards")
    @PreAuthorize("hasAuthority('staff:read') and hasAuthority('id_card:bulk')")
    @Operation(summary = "ID cards for everyone working here, on leave included (PDF)")
    public ResponseEntity<byte[]> forAllStaff(@RequestParam(required = false) String look,
                                              @RequestParam(required = false) String validFor,
                                              @RequestParam(required = false) String output) {
        return pdf(service.forAllStaff(look, IdCardService.ValidFor.of(validFor), IdCardService.Output.of(output)));
    }

    @GetMapping("/staff/{id}/id-card")
    @PreAuthorize("hasAuthority('staff:read')")
    @Operation(summary = "One staff member's ID card (PDF); only for someone working here now")
    public ResponseEntity<byte[]> forStaffMember(@PathVariable UUID id) {
        return pdf(service.forStaffMember(id));
    }

    @GetMapping("/staff/{id}/id-card/preview")
    @PreAuthorize("hasAuthority('staff:read')")
    @Operation(summary = "A picture of one staff member's ID card, to look at before downloading or printing")
    public ResponseEntity<byte[]> previewForStaffMember(@PathVariable UUID id) {
        return png(service.previewForStaffMember(id), service.logoCheck());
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
                .header("X-Two-Sided", String.valueOf(preview.twoSided()))
                .header("X-Without-Photo", String.valueOf(preview.withoutPhoto()))
                .body(preview.png());
    }

    private static ResponseEntity<byte[]> pdf(IdCardFile file) {
        return ResponseEntity.ok()
                // A zip of pictures or of one PDF a card (2026-12-11), else a PDF.
                .contentType(file.fileName().endsWith(".zip") ? MediaType.parseMediaType("application/zip") : MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.fileName()).build().toString())
                // Children's and staff's photos: never kept by a shared cache.
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(file.pdf());
    }
}
