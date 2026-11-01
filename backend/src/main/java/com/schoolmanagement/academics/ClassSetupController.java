package com.schoolmanagement.academics;

import com.schoolmanagement.academics.dto.ClassSetupStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The class set-up guide's counts. Read only; {@code academics:read}, as for the Classes page. */
@RestController
@RequestMapping("/api/v1/academics")
@Tag(name = "Academics")
public class ClassSetupController {

    private final ClassSetupService setup;

    public ClassSetupController(ClassSetupService setup) {
        this.setup = setup;
    }

    @GetMapping("/setup-status")
    @PreAuthorize("hasAuthority('academics:read')")
    @Operation(summary = "How far class set-up has got this school year: sections, class teachers, subject teachers, placed students")
    public ResponseEntity<ClassSetupStatus> status() {
        return ResponseEntity.ok(setup.status());
    }
}
