package com.schoolmanagement.people.idcard;

import com.schoolmanagement.people.idcard.IdCardStyleService.StyleView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * A school's saved card styles (owner, 2026-12-03): "Copy and edit" saves one. The existing card design permission,
 * as for the rest of the Design page; no new permission.
 */
@RestController
@RequestMapping("/api/v1/settings/id-card-design/styles")
@PreAuthorize("hasAuthority('id_card:design')")
@Tag(name = "ID card styles", description = "A school's own saved card styles: options only, at most 20")
public class IdCardStyleController {

    public record NewStyle(@NotNull IdCardDesignController.Kind kind, String name, IdCardStyleOptions options) {
    }

    public record ChangedStyle(String name, IdCardStyleOptions options) {
    }

    /** The editor's live preview: these options, on a sample card, this side. */
    public record PreviewStyle(@NotNull IdCardDesignController.Kind kind, IdCardStyleOptions options,
                               IdCardLayoutPdf.Side side) {
    }

    private final IdCardStyleService service;
    private final IdCardService idCards;

    public IdCardStyleController(IdCardStyleService service, IdCardService idCards) {
        this.service = service;
        this.idCards = idCards;
    }

    @PostMapping("/preview")
    @Operation(summary = "The style editor's live preview: one side of a sample card in these options; saves nothing")
    public ResponseEntity<byte[]> preview(@Valid @RequestBody PreviewStyle request) {
        var picture = idCards.previewStyle(request.kind() == IdCardDesignController.Kind.STAFF ? BuiltInDesigns.Kind.STAFF
                : BuiltInDesigns.Kind.STUDENT, options(request.options()),
                request.side() == null ? IdCardLayoutPdf.Side.FRONT : request.side());
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.IMAGE_PNG)
                .cacheControl(org.springframework.http.CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(picture.png());
    }

    /** Where the free designer starts (owner, 2026-12-11). */
    @GetMapping("/starter")
    @Operation(summary = "A card to start the free designer from: a Modern design, My own picture, or a blank card")
    public CardLayout starter(@org.springframework.web.bind.annotation.RequestParam String kind,
                              @org.springframework.web.bind.annotation.RequestParam(required = false) String from) {
        return idCards.starter("STAFF".equals(kind) ? BuiltInDesigns.Kind.STAFF : BuiltInDesigns.Kind.STUDENT, from);
    }

    /** A card made from a template, laid out item by item, to move about by hand (owner, 2026-12-12). */
    @PostMapping("/layout")
    @Operation(summary = "A card made from a template, item by item, for the free designer; saves nothing")
    public CardLayout layoutOf(@Valid @RequestBody PreviewStyle request) {
        return idCards.layoutOf(request.kind() == IdCardDesignController.Kind.STAFF ? BuiltInDesigns.Kind.STAFF
                : BuiltInDesigns.Kind.STUDENT, options(request.options()));
    }

    /** The twenty ready templates for the designer's gallery (owner, 2026-12-11). */
    @GetMapping("/templates")
    @Operation(summary = "The ready card templates the free designer can start from")
    public List<StarterTemplates.Template> templates() {
        return idCards.templates();
    }

    @GetMapping("/starter/preview")
    @Operation(summary = "A small picture of a template or start-from card's front, on a made-up sample")
    public ResponseEntity<byte[]> starterPreview(@org.springframework.web.bind.annotation.RequestParam String kind,
                                                 @org.springframework.web.bind.annotation.RequestParam String from) {
        var picture = idCards.starterPreview("STAFF".equals(kind) ? BuiltInDesigns.Kind.STAFF : BuiltInDesigns.Kind.STUDENT, from);
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.IMAGE_PNG)
                .cacheControl(org.springframework.http.CacheControl.maxAge(java.time.Duration.ofMinutes(10)).cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .body(picture.png());
    }

    @GetMapping
    @Operation(summary = "The school's saved card styles")
    public List<StyleView> list() {
        return service.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Save a new card style; at most 20 per school")
    public StyleView create(@Valid @RequestBody NewStyle request) {
        return service.create(request.kind() == IdCardDesignController.Kind.STAFF ? BuiltInDesigns.Kind.STAFF
                : BuiltInDesigns.Kind.STUDENT, request.name(), options(request.options()));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Change a saved card style's name or options")
    public StyleView change(@PathVariable UUID id, @RequestBody ChangedStyle request) {
        return service.change(id, request.name(), options(request.options()));
    }

    @PutMapping("/{id}/draft")
    @Operation(summary = "Save changes to a card style as a draft; what prints stays as it is")
    public StyleView saveDraft(@PathVariable UUID id, @RequestBody ChangedStyle request) {
        return service.saveDraft(id, request.name(), options(request.options()));
    }

    @DeleteMapping("/{id}/draft")
    @Operation(summary = "Throw away a card style's draft")
    public StyleView discardDraft(@PathVariable UUID id) {
        return service.discardDraft(id);
    }

    @PutMapping("/{id}/use")
    @Operation(summary = "Save a card style and make it print for its kind of card, in one go")
    public IdCardDesignService.DesignView saveAndUse(@PathVariable UUID id, @RequestBody ChangedStyle request) {
        return service.saveAndUse(id, request.name(), options(request.options()));
    }

    @org.springframework.web.bind.annotation.PostMapping("/{id}/default")
    @Operation(summary = "This saved style prints for its kind of card from now on")
    public IdCardDesignService.DesignView makeDefault(@PathVariable UUID id) {
        return service.makeDefault(id);
    }

    @org.springframework.web.bind.annotation.PostMapping("/{id}/try-print")
    @Operation(summary = "One sample card in this saved style, on A4; saves nothing")
    public ResponseEntity<byte[]> tryPrint(@PathVariable UUID id) {
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.APPLICATION_PDF)
                .cacheControl(org.springframework.http.CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(service.tryPrint(id));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Remove a saved card style")
    public ResponseEntity<Void> remove(@PathVariable UUID id) {
        service.remove(id);
        return ResponseEntity.noContent().build();
    }

    private static IdCardStyleOptions options(IdCardStyleOptions options) {
        return options == null ? new IdCardStyleOptions(null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null) : options;
    }
}
