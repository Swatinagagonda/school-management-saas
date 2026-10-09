package com.schoolmanagement.finance.online;

import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.finance.online.dto.OnlinePaymentDtos;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Online payments for the school (settings, payments, refunds:
 * {@code payment_gateway:manage}) and for a parent in the portal (Pay now).
 */
@RestController
@Tag(name = "Online payment", description = "A school's Razorpay settings, its online payments, and Pay now")
public class OnlinePaymentController {

    private final OnlineSettingsService settings;
    private final OnlinePaymentService payments;
    private final PortalPayService portal;

    public OnlinePaymentController(OnlineSettingsService settings, OnlinePaymentService payments,
                                   PortalPayService portal) {
        this.settings = settings;
        this.payments = payments;
        this.portal = portal;
    }

    @GetMapping("/api/v1/online-payments/settings")
    @PreAuthorize("hasAuthority('payment_gateway:manage')")
    @Operation(summary = "The school's Razorpay settings; secrets never shown")
    public ResponseEntity<OnlinePaymentDtos.Settings> settings() {
        return ResponseEntity.ok(settings.settings());
    }

    @PutMapping("/api/v1/online-payments/settings")
    @PreAuthorize("hasAuthority('payment_gateway:manage')")
    @Operation(summary = "Change the keys or turn online payments on; a blank secret is kept as it is")
    public ResponseEntity<OnlinePaymentDtos.Settings> update(@Valid @RequestBody OnlinePaymentDtos.UpdateSettings request) {
        return ResponseEntity.ok(settings.update(request));
    }

    @PostMapping("/api/v1/online-payments/settings/check")
    @PreAuthorize("hasAuthority('payment_gateway:manage')")
    @Operation(summary = "Ask the gateway whether it accepts the keys")
    public ResponseEntity<OnlinePaymentDtos.Check> check() {
        return ResponseEntity.ok(settings.check());
    }

    @GetMapping("/api/v1/online-payments")
    @PreAuthorize("hasAuthority('payment_gateway:manage')")
    @Operation(summary = "Payments the gateway reported, newest first")
    public ResponseEntity<PageResponse<OnlinePaymentDtos.Entry>> list(
            @RequestParam(required = false) OnlinePayment.Status status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "25") int size) {
        return ResponseEntity.ok(payments.list(status, page, size));
    }

    @PostMapping("/api/v1/online-payments/{id}/refunded")
    @PreAuthorize("hasAuthority('payment_gateway:manage')")
    @Operation(summary = "Record that a Refund due was refunded in the gateway's dashboard")
    public ResponseEntity<OnlinePaymentDtos.Entry> refunded(@PathVariable UUID id,
                                                            @Valid @RequestBody OnlinePaymentDtos.MarkRefunded request) {
        return ResponseEntity.ok(payments.markRefunded(id, request.note()));
    }

    @GetMapping("/api/v1/portal/online-payments")
    @PreAuthorize("hasAuthority('portal:parent') and hasAuthority('portal:fees')")
    @Operation(summary = "Whether the school takes fees online: whether to offer Pay now")
    public ResponseEntity<OnlinePaymentDtos.Availability> available() {
        return ResponseEntity.ok(new OnlinePaymentDtos.Availability(portal.available()));
    }

    @PostMapping("/api/v1/portal/children/{childId}/invoices/{invoiceId}/pay")
    @PreAuthorize("hasAuthority('portal:parent') and hasAuthority('portal:fees')")
    @Operation(summary = "The pay page for one of this parent's child's invoices")
    public ResponseEntity<OnlinePaymentDtos.PayLink> payLink(@PathVariable UUID childId, @PathVariable UUID invoiceId) {
        return ResponseEntity.ok(new OnlinePaymentDtos.PayLink(portal.payLink(childId, invoiceId)));
    }
}
