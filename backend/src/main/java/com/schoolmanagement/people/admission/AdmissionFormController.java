package com.schoolmanagement.people.admission;

import com.schoolmanagement.people.admission.dto.AdmissionFormPrint;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** A student's admission form, ready to print. Whoever may read the student may print it. */
@RestController
@RequestMapping("/api/v1/students")
@Tag(name = "Admission form", description = "A student's admission form, ready to print")
public class AdmissionFormController {

    private final AdmissionFormService service;

    public AdmissionFormController(AdmissionFormService service) {
        this.service = service;
    }

    @GetMapping("/{id}/admission-form")
    @PreAuthorize("hasAuthority('student:read')")
    @Operation(summary = "Everything the printed admission form shows, with the school's header")
    public ResponseEntity<AdmissionFormPrint> print(@PathVariable UUID id) {
        return ResponseEntity.ok(service.print(id));
    }
}
