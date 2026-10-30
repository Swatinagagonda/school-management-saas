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
@PreAuthorize("hasAuthority('school:configure')")
@Tag(name = "ID card design", description = "Each school's own ID card colour, logo corner and details")
public class IdCardDesignController {

    /** Whose card a preview is drawn on. */
    public enum Kind { STUDENT, STAFF }

    /**
     * A design to preview, on a student's card or a staff card (STUDENT when
     * not given), and optionally whose card to show it on.
     */
    public record PreviewRequest(String brandColour, String logoPosition, List<String> fields,
                                 List<String> staffFields, Kind kind, UUID studentId, UUID staffId) {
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
        Chosen chosen = new Chosen(request.brandColour(), request.logoPosition(), request.fields(),
                request.staffFields());
        var picture = request.kind() == Kind.STAFF
                ? service.previewStaff(chosen, request.staffId())
                : service.preview(chosen, request.studentId());
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(picture.png());
    }
}
