package com.schoolmanagement.people.idcard;

import com.schoolmanagement.people.idcard.IdCardDesignPolicy.Chosen;
import com.schoolmanagement.people.idcard.IdCardDesignService.DesignView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** A school's own ID card design, for whoever configures the school. */
@RestController
@RequestMapping("/api/v1/settings/id-card-design")
@PreAuthorize("hasAuthority('id_card:design')")
@Tag(name = "ID card design", description = "Each school's own ID card colour, logo corner and details")
public class IdCardDesignController {

    /** Whose card a preview is drawn on. */
    public enum Kind { STUDENT, STAFF }

    /**
     * A design to preview, on a student's card or a staff card (STUDENT when
     * not given), and optionally whose card to show it on.
     */
    public record PreviewRequest(String brandColour, String logoPosition, List<String> fields,
                                 List<String> staffFields, String look, String staffLook, String staffBrandColour,
                                 String staffLogoPosition, Boolean back, Boolean staffBack, Kind kind,
                                 UUID studentId, UUID staffId, IdCardLayoutPdf.Side side, String photoShape,
                                 String staffPhotoShape, String textSize, String staffTextSize, String schoolName,
                                 String staffSchoolName) {

        Chosen chosen() {
            return new Chosen(brandColour, logoPosition, fields, staffFields, look, staffLook, staffBrandColour,
                    staffLogoPosition, back, staffBack, photoShape, staffPhotoShape, textSize, staffTextSize,
                    schoolName, staffSchoolName);
        }

        BuiltInDesigns.Kind cardKind() {
            return kind == Kind.STAFF ? BuiltInDesigns.Kind.STAFF : BuiltInDesigns.Kind.STUDENT;
        }
    }

    private final IdCardDesignService service;

    public IdCardDesignController(IdCardDesignService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "The design in use, who last changed it, what may be chosen, and how the logo will print")
    public ResponseEntity<DesignView> get() {
        return ResponseEntity.ok(service.get());
    }

    @PutMapping
    @Operation(summary = "Save the design")
    public ResponseEntity<DesignView> save(@RequestBody Chosen chosen) {
        return ResponseEntity.ok(service.save(chosen));
    }

    @PostMapping("/reset")
    @Operation(summary = "Back to the default: Classic, navy, logo top right, every detail")
    public ResponseEntity<DesignView> reset() {
        return ResponseEntity.ok(service.reset());
    }

    @PostMapping("/preview")
    @Operation(summary = "A card in a design that is not saved yet, on a chosen or picked student or member of staff")
    public ResponseEntity<byte[]> preview(@RequestBody PreviewRequest request) {
        var picture = service.preview(request.chosen(), request.cardKind(),
                request.kind() == Kind.STAFF ? request.staffId() : request.studentId(),
                request.side() == null ? IdCardLayoutPdf.Side.FRONT : request.side());
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(picture.png());
    }

    @PostMapping(path = "/picture/{kind}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Set the school's own card picture for student or staff cards (PNG or JPEG, up to 2 MB)")
    public ResponseEntity<DesignView> uploadPicture(@org.springframework.web.bind.annotation.PathVariable Kind kind,
            @org.springframework.web.bind.annotation.RequestParam("file") org.springframework.web.multipart.MultipartFile file)
            throws java.io.IOException {
        return ResponseEntity.ok(service.uploadPicture(cardKind(kind), file.getBytes()));
    }

    @GetMapping("/picture/{kind}")
    @Operation(summary = "The school's own card picture for student or staff cards")
    public ResponseEntity<byte[]> picture(@org.springframework.web.bind.annotation.PathVariable Kind kind) {
        return service.picture(cardKind(kind))
                .map(p -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(p.contentType()))
                        .cacheControl(CacheControl.maxAge(java.time.Duration.ofDays(1)).cachePrivate())
                        .header("X-Content-Type-Options", "nosniff")
                        .body(p.content()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @org.springframework.web.bind.annotation.DeleteMapping("/picture/{kind}")
    @Operation(summary = "Remove the school's own card picture; cards that used it print in Classic")
    public ResponseEntity<DesignView> removePicture(@org.springframework.web.bind.annotation.PathVariable Kind kind) {
        return ResponseEntity.ok(service.removePicture(cardKind(kind)));
    }

    @PostMapping(path = "/signature", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Set a signature for ID cards only (PNG or JPEG, up to 2 MB); without one, cards use the school profile's")
    public ResponseEntity<DesignView> uploadSignature(
            @org.springframework.web.bind.annotation.RequestParam("file") org.springframework.web.multipart.MultipartFile file)
            throws java.io.IOException {
        return ResponseEntity.ok(service.uploadSignature(file.getBytes()));
    }

    @GetMapping("/signature")
    @Operation(summary = "The signature uploaded for ID cards")
    public ResponseEntity<byte[]> signature() {
        return service.signature()
                .map(p -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(p.contentType()))
                        .cacheControl(CacheControl.maxAge(java.time.Duration.ofDays(1)).cachePrivate())
                        .header("X-Content-Type-Options", "nosniff")
                        .body(p.content()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @org.springframework.web.bind.annotation.DeleteMapping("/signature")
    @Operation(summary = "Remove the ID card signature; cards use the school profile's signature again")
    public ResponseEntity<DesignView> removeSignature() {
        return ResponseEntity.ok(service.removeSignature());
    }

    @PostMapping(path = "/back-picture/{kind}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Set the school's own picture for the back of student or staff cards (PNG or JPEG, up to 2 MB)")
    public ResponseEntity<DesignView> uploadBackPicture(@org.springframework.web.bind.annotation.PathVariable Kind kind,
            @org.springframework.web.bind.annotation.RequestParam("file") org.springframework.web.multipart.MultipartFile file)
            throws java.io.IOException {
        return ResponseEntity.ok(service.uploadBackPicture(cardKind(kind), file.getBytes()));
    }

    @GetMapping("/back-picture/{kind}")
    @Operation(summary = "The school's own picture for the back of student or staff cards")
    public ResponseEntity<byte[]> backPicture(@org.springframework.web.bind.annotation.PathVariable Kind kind) {
        return service.backPicture(cardKind(kind))
                .map(p -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(p.contentType()))
                        .cacheControl(CacheControl.maxAge(java.time.Duration.ofDays(1)).cachePrivate())
                        .header("X-Content-Type-Options", "nosniff")
                        .body(p.content()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @org.springframework.web.bind.annotation.DeleteMapping("/back-picture/{kind}")
    @Operation(summary = "Remove the back picture; backs that used it print plain")
    public ResponseEntity<DesignView> removeBackPicture(@org.springframework.web.bind.annotation.PathVariable Kind kind) {
        return ResponseEntity.ok(service.removeBackPicture(cardKind(kind)));
    }

    private static BuiltInDesigns.Kind cardKind(Kind kind) {
        return kind == Kind.STAFF ? BuiltInDesigns.Kind.STAFF : BuiltInDesigns.Kind.STUDENT;
    }

    /** "Make default" on a ready-made look: it prints for this kind of card, and no saved style does. */
    public record DefaultLook(Kind kind, String look) {
    }

    @PostMapping("/default")
    @Operation(summary = "A ready-made look prints for student or staff cards from now on, instead of any saved style")
    public ResponseEntity<DesignView> makeLookDefault(@RequestBody DefaultLook request) {
        return ResponseEntity.ok(service.makeLookDefault(cardKind(request.kind()), request.look()));
    }

    @PostMapping("/try-print")
    @Operation(summary = "One sample card on A4, front and back, as the cards will print in these choices; saves nothing")
    public ResponseEntity<byte[]> tryPrint(@RequestBody PreviewRequest request) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(service.tryPrint(request.chosen(), request.cardKind()));
    }
}
