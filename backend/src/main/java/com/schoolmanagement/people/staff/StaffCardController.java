package com.schoolmanagement.people.staff;

import com.schoolmanagement.people.staff.dto.StaffCardCheck;
import com.schoolmanagement.people.staff.dto.StaffCardStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Staff ID cards after printing: the office's switch-off, switch-on and new
 * card; the verify page for anyone on the staff. The code a scan read arrives
 * in the request body, never in the address, so no server log keeps it.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Staff ID cards", description = "Switch a staff card off or on, issue a new one, check a scanned card")
public class StaffCardController {

    /** Why the office switched a card off, if it says. */
    public record SwitchOffRequest(@Size(max = 200) String reason) {
    }

    /** What the scan read: the QR code's link, or the code in it. */
    public record CheckRequest(@NotBlank @Size(max = 300) String code) {
    }

    private final StaffCardService service;

    public StaffCardController(StaffCardService service) {
        this.service = service;
    }

    @GetMapping("/staff/{id}/card")
    @PreAuthorize("hasAuthority('staff:update')")
    @Operation(summary = "Whether the staff member's ID card works, and if not why and since when")
    public ResponseEntity<StaffCardStatus> status(@PathVariable UUID id) {
        return ResponseEntity.ok(service.status(id));
    }

    @PostMapping("/staff/{id}/card/switch-off")
    @PreAuthorize("hasAuthority('staff:update')")
    @Operation(summary = "Switch the card off: it fails the verify page and cannot check in")
    public ResponseEntity<StaffCardStatus> switchOff(@PathVariable UUID id, @Valid @RequestBody SwitchOffRequest request) {
        return ResponseEntity.ok(service.switchOff(id, request.reason()));
    }

    @PostMapping("/staff/{id}/card/switch-on")
    @PreAuthorize("hasAuthority('staff:update')")
    @Operation(summary = "Switch the card back on")
    public ResponseEntity<StaffCardStatus> switchOn(@PathVariable UUID id) {
        return ResponseEntity.ok(service.switchOn(id));
    }

    @PostMapping("/staff/{id}/card/reissue")
    @PreAuthorize("hasAuthority('staff:update')")
    @Operation(summary = "A new card for a lost or stolen one: a new code, the old card stops working at once")
    public ResponseEntity<StaffCardStatus> reissue(@PathVariable UUID id) {
        return ResponseEntity.ok(service.reissue(id));
    }

    @PostMapping("/staff-cards/check")
    @PreAuthorize("hasAuthority('staff_card:verify')")
    @Operation(summary = "The verify page: whose card this is, and whether it is valid")
    public ResponseEntity<StaffCardCheck> check(@Valid @RequestBody CheckRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.check(request.code()));
    }
}
