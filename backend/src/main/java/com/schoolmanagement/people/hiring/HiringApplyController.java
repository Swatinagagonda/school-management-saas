package com.schoolmanagement.people.hiring;

import com.schoolmanagement.people.hiring.HiringApplyService.LinkSettings;
import com.schoolmanagement.people.hiring.HiringApplyService.SettingsRequest;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The school's apply link settings, step A2, behind hiring:manage (owner, 2026-12-16). */
@RestController
@RequestMapping("/api/v1/hiring/apply-link")
@PreAuthorize("hasAuthority('hiring:manage')")
public class HiringApplyController {

    private final HiringApplyService service;

    public HiringApplyController(HiringApplyService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "The apply link: open or not, its address and the posts open")
    public LinkSettings settings() {
        return service.settings();
    }

    @PutMapping
    @Operation(summary = "Open or close the apply link and set its posts (with the version seen)")
    public LinkSettings save(@RequestBody SettingsRequest request) {
        return service.save(request);
    }

    @PostMapping("/renew")
    @Operation(summary = "Make a new link: the old one stops working at once")
    public LinkSettings renew(@RequestParam Long version) {
        return service.renew(version);
    }
}
