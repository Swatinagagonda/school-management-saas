package com.schoolmanagement.people.idcard;

import com.schoolmanagement.people.idcard.BuiltInDesigns.Kind;
import com.schoolmanagement.people.idcard.CardDesignsService.DesignSummary;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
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

import java.util.List;

/**
 * ID cards › Design (owner, 2026-11-30). Looking at designs is for whoever prints cards or designs them; changing
 * which designs exist and which one prints is for the school admin (school:configure). No new permission.
 */
@RestController
@RequestMapping("/api/v1/id-card-designs")
@Tag(name = "ID card designs", description = "Ready-made and the school's own card designs, for students and staff")
public class CardDesignsController {

    private static final String LOOK = "hasAnyAuthority('school:configure', 'id_card:bulk')";
    private static final String CHANGE = "hasAuthority('school:configure')";

    public record BlankRequest(@NotNull Kind kind, @NotNull Boolean portrait) {
    }

    public record DefaultRequest(@NotNull Kind kind, @NotBlank String id) {
    }

    private final CardDesignsService designs;

    public CardDesignsController(CardDesignsService designs) {
        this.designs = designs;
    }

    @GetMapping
    @PreAuthorize(LOOK)
    @Operation(summary = "The ready-made designs and the school's own, for student or staff cards, with the one that prints")
    public List<DesignSummary> list(@RequestParam Kind kind) {
        return designs.list(kind);
    }

    @GetMapping("/{id}/preview")
    @PreAuthorize(LOOK)
    @Operation(summary = "One side of a design on a sample card, as a picture")
    public ResponseEntity<byte[]> preview(@PathVariable String id, @RequestParam Kind kind,
                                          @RequestParam(defaultValue = "FRONT") IdCardLayoutPdf.Side side) {
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                // A real child's or staff member's photo may be on it: never kept by a shared cache.
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(designs.preview(kind, id, side).png());
    }

    @GetMapping("/{id}/try-print")
    @PreAuthorize(LOOK)
    @Operation(summary = "One sample card on A4, front and back, exactly as the real cards print")
    public ResponseEntity<byte[]> tryPrint(@PathVariable String id, @RequestParam Kind kind) {
        CardDesignsService.TryPrint file = designs.tryPrint(kind, id);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(file.fileName()).build().toString())
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(file.pdf());
    }

    @PostMapping("/{id}/copy")
    @PreAuthorize(CHANGE)
    @Operation(summary = "Copy a design to change it")
    public DesignSummary copy(@PathVariable String id, @RequestParam Kind kind) {
        return designs.copy(kind, id);
    }

    @PostMapping("/blank")
    @PreAuthorize(CHANGE)
    @Operation(summary = "Start a blank card, upright or sideways")
    public DesignSummary blank(@Valid @RequestBody BlankRequest request) {
        return designs.blank(request.kind(), request.portrait());
    }

    @PutMapping("/default")
    @PreAuthorize(CHANGE)
    @Operation(summary = "Choose the design that prints for student or staff cards")
    public List<DesignSummary> makeDefault(@Valid @RequestBody DefaultRequest request) {
        return designs.makeDefault(request.kind(), request.id());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize(CHANGE)
    @Operation(summary = "Delete one of the school's own designs; Classic prints again if it was the one printing")
    public List<DesignSummary> delete(@PathVariable String id, @RequestParam Kind kind) {
        return designs.delete(kind, id);
    }
}
