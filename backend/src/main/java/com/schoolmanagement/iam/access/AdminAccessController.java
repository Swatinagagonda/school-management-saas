package com.schoolmanagement.iam.access;

import com.schoolmanagement.iam.access.AdminAccessService.AdminView;
import com.schoolmanagement.iam.access.AdminFeature.FeesLevel;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * Admin access (owner, 2026-11-30): the principal chooses which features each school admin may use. Needs the
 * existing role:manage, which the principal holds and the school admin does not.
 */
@RestController
@RequestMapping("/api/v1/admin-access")
@PreAuthorize("hasAuthority('role:manage')")
@Tag(name = "Admin access", description = "Which features each school admin may use; the principal decides")
public class AdminAccessController {

    public record Switch(String id, String label, String description) {
    }

    public record Level(String id, String label, String description) {
    }

    /** The admins, and the switches to show: the page's whole content. */
    public record AdminAccessPage(List<AdminView> admins, List<Switch> switches, List<Level> feesLevels) {
    }

    public record ChangeRequest(List<String> features, @NotNull FeesLevel fees) {
    }

    private final AdminAccessService service;

    public AdminAccessController(AdminAccessService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "The school's admin accounts with what is switched on for each, and the switches")
    public AdminAccessPage page() {
        return pageOf(service.list());
    }

    /** The page's content for these admins; the Super Admin's fallback uses it too. */
    public static AdminAccessPage pageOf(List<AdminView> admins) {
        return new AdminAccessPage(admins,
                Arrays.stream(AdminFeature.values()).map(f -> new Switch(f.name(), f.label(), f.description())).toList(),
                Arrays.stream(FeesLevel.values()).map(l -> new Level(l.name(), l.label(), l.description())).toList());
    }

    @PutMapping("/{adminId}")
    @Operation(summary = "Switch features on or off for one admin, and set their Fees level")
    public AdminView change(@PathVariable UUID adminId, @Valid @RequestBody ChangeRequest request) {
        return service.change(adminId, AdminAccessService.parse(request.features()), request.fees());
    }
}
