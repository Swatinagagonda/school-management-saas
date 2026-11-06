package com.schoolmanagement.platform.school;

import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.finance.FeePrintService;
import com.schoolmanagement.finance.dto.Letterhead;
import com.schoolmanagement.tenant.TenantContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The school's letterhead for any printout (owner, 2026-11-06): name, contact lines, affiliation and UDISE
 * numbers, and whether the watermark is on. Only what the top of a printed page already shows, so anyone
 * signed in to the school may read it, as a clerk printing a receipt already can.
 */
@RestController
@Tag(name = "Printouts", description = "The shared letterhead of every printout")
public class LetterheadController {

    private final SchoolRepository schools;

    public LetterheadController(SchoolRepository schools) {
        this.schools = schools;
    }

    @GetMapping("/api/v1/print/letterhead")
    @PreAuthorize("isAuthenticated()")
    @Transactional(readOnly = true)
    @Operation(summary = "The school's letterhead for printouts")
    public ResponseEntity<Letterhead> letterhead() {
        Long schoolId = TenantContext.require();
        School school = schools.findById(schoolId).orElseThrow(() -> ResourceNotFoundException.of("School", schoolId));
        return ResponseEntity.ok(FeePrintService.letterhead(school));
    }
}
