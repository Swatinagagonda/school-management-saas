package com.schoolmanagement.academics;

import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.ClassSubjectRequest;
import com.schoolmanagement.academics.dto.ClassSubjectResponse;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.academics.dto.SubjectRequest;
import com.schoolmanagement.academics.dto.SubjectResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/**
 * Classes, sections, subjects and curriculum for the caller's school.
 *
 * <p>No school id parameter anywhere: the tenant comes from the verified
 * token, Hibernate filters every query by it, and a PostgreSQL policy enforces
 * the same rule independently.
 *
 * <p>Reading is separated from managing. A class teacher needs the class list
 * to take a register, but has no business renaming a grade, so
 * {@code academics:read} and {@code academics:manage} are distinct permissions
 * and the roles in V3 hand out only the first to teaching staff.
 */
@RestController
@RequestMapping("/api/v1/academics")
@Tag(name = "Academics", description = "Classes, sections, subjects and curriculum")
public class AcademicsController {

    private final AcademicStructureService structureService;

    public AcademicsController(AcademicStructureService structureService) {
        this.structureService = structureService;
    }

    // ---------------------------------------------------------------- classes

    @GetMapping("/classes")
    @PreAuthorize("hasAuthority('academics:read')")
    @Operation(summary = "All classes with their sections and live occupancy")
    public ResponseEntity<List<ClassResponse>> listClasses() {
        return ResponseEntity.ok(structureService.listClasses());
    }

    @PostMapping("/classes")
    @PreAuthorize("hasAuthority('academics:manage')")
    @Operation(summary = "Create a class")
    public ResponseEntity<ClassResponse> createClass(@Valid @RequestBody ClassRequest request) {
        ClassResponse created = structureService.createClass(request);
        return ResponseEntity
                .created(URI.create("/api/v1/academics/classes/" + created.id()))
                .body(created);
    }

    @PutMapping("/classes/{id}")
    @PreAuthorize("hasAuthority('academics:manage')")
    @Operation(summary = "Rename a class or change its level")
    public ResponseEntity<ClassResponse> updateClass(@PathVariable UUID id,
                                                     @Valid @RequestBody ClassRequest request) {
        return ResponseEntity.ok(structureService.updateClass(id, request));
    }

    @DeleteMapping("/classes/{id}")
    @PreAuthorize("hasAuthority('academics:manage')")
    @Operation(summary = "Archive a class; refused if any student has been enrolled in it")
    public ResponseEntity<Void> deleteClass(@PathVariable UUID id) {
        structureService.deleteClass(id);
        return ResponseEntity.noContent().build();
    }

    // --------------------------------------------------------------- sections

    @GetMapping("/sections")
    @PreAuthorize("hasAuthority('academics:read')")
    @Operation(summary = "Every section in the school, for pickers")
    public ResponseEntity<List<SectionResponse>> listSections() {
        return ResponseEntity.ok(structureService.listAllSections());
    }

    @PostMapping("/classes/{classId}/sections")
    @PreAuthorize("hasAuthority('academics:manage')")
    @Operation(summary = "Add a section to a class")
    public ResponseEntity<SectionResponse> createSection(
            @PathVariable UUID classId, @Valid @RequestBody SectionRequest request) {

        SectionResponse created = structureService.createSection(classId, request);
        return ResponseEntity
                .created(URI.create("/api/v1/academics/sections/" + created.id()))
                .body(created);
    }

    @PutMapping("/sections/{id}")
    @PreAuthorize("hasAuthority('academics:manage')")
    @Operation(summary = "Update a section's name, capacity or class teacher")
    public ResponseEntity<SectionResponse> updateSection(
            @PathVariable UUID id, @Valid @RequestBody SectionRequest request) {
        return ResponseEntity.ok(structureService.updateSection(id, request));
    }

    @DeleteMapping("/sections/{id}")
    @PreAuthorize("hasAuthority('academics:manage')")
    @Operation(summary = "Archive a section; refused if any student has been enrolled in it")
    public ResponseEntity<Void> deleteSection(@PathVariable UUID id) {
        structureService.deleteSection(id);
        return ResponseEntity.noContent().build();
    }

    // --------------------------------------------------------------- subjects

    @GetMapping("/subjects")
    @PreAuthorize("hasAuthority('academics:read')")
    @Operation(summary = "All subjects offered by the school")
    public ResponseEntity<List<SubjectResponse>> listSubjects() {
        return ResponseEntity.ok(structureService.listSubjects());
    }

    @PostMapping("/subjects")
    @PreAuthorize("hasAuthority('academics:manage')")
    @Operation(summary = "Create a subject; the code is normalised to uppercase")
    public ResponseEntity<SubjectResponse> createSubject(
            @Valid @RequestBody SubjectRequest request) {

        SubjectResponse created = structureService.createSubject(request);
        return ResponseEntity
                .created(URI.create("/api/v1/academics/subjects/" + created.id()))
                .body(created);
    }

    @PutMapping("/subjects/{id}")
    @PreAuthorize("hasAuthority('academics:manage')")
    @Operation(summary = "Update a subject")
    public ResponseEntity<SubjectResponse> updateSubject(
            @PathVariable UUID id, @Valid @RequestBody SubjectRequest request) {
        return ResponseEntity.ok(structureService.updateSubject(id, request));
    }

    @DeleteMapping("/subjects/{id}")
    @PreAuthorize("hasAuthority('academics:manage')")
    @Operation(summary = "Archive a subject; refused while any class studies it")
    public ResponseEntity<Void> deleteSubject(@PathVariable UUID id) {
        structureService.deleteSubject(id);
        return ResponseEntity.noContent().build();
    }

    // ------------------------------------------------------------- curriculum

    @GetMapping("/classes/{classId}/subjects")
    @PreAuthorize("hasAuthority('academics:read')")
    @Operation(summary = "What a class studies this session, with the teacher of each subject")
    public ResponseEntity<List<ClassSubjectResponse>> curriculum(@PathVariable UUID classId) {
        return ResponseEntity.ok(structureService.listCurriculum(classId));
    }

    @PostMapping("/classes/{classId}/subjects")
    @PreAuthorize("hasAuthority('academics:manage')")
    @Operation(summary = "Add a subject to a class's curriculum, with its mark scheme")
    public ResponseEntity<ClassSubjectResponse> addSubjectToClass(
            @PathVariable UUID classId, @Valid @RequestBody ClassSubjectRequest request) {
        return ResponseEntity.ok(structureService.addSubjectToClass(classId, request));
    }

    @DeleteMapping("/classes/{classId}/subjects/{subjectId}")
    @PreAuthorize("hasAuthority('academics:manage')")
    @Operation(summary = "Remove a subject from a class's curriculum")
    public ResponseEntity<Void> removeSubjectFromClass(@PathVariable UUID classId,
                                                       @PathVariable UUID subjectId) {
        structureService.removeSubjectFromClass(classId, subjectId);
        return ResponseEntity.noContent().build();
    }
}
