package com.schoolmanagement.platform.school;

import com.schoolmanagement.platform.school.dto.SchoolResponse;
import com.schoolmanagement.platform.school.dto.UpdateSchoolRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The caller's own school.
 *
 * <p>Mapped at {@code /settings/school} rather than {@code /schools/{id}}:
 * there is exactly one school a user can administer, and giving it an id
 * parameter would invite an ownership check that someone will forget.
 */
@RestController
@RequestMapping("/api/v1/settings/school")
@Tag(name = "School settings", description = "Profile and preferences of your school")
public class SchoolAdminController {

    private final SchoolAdminService schoolAdminService;

    public SchoolAdminController(SchoolAdminService schoolAdminService) {
        this.schoolAdminService = schoolAdminService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('school:read')")
    @Operation(summary = "Your school profile and settings")
    public ResponseEntity<SchoolResponse> get() {
        return ResponseEntity.ok(schoolAdminService.getCurrentSchool());
    }

    @PutMapping
    @PreAuthorize("hasAuthority('school:configure')")
    @Operation(summary = "Update your school profile and settings")
    public ResponseEntity<SchoolResponse> update(@Valid @RequestBody UpdateSchoolRequest request) {
        return ResponseEntity.ok(schoolAdminService.updateCurrentSchool(request));
    }
}
