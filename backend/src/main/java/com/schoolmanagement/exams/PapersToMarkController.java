package com.schoolmanagement.exams;

import com.schoolmanagement.exams.dto.PaperToMark;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * The signed-in teacher's own papers to mark. Read only; {@code marks:enter} as for the marks grid, and the
 * list is limited to the caller's own assignments (see {@link PapersToMarkService}).
 */
@RestController
@RequestMapping("/api/v1/results")
@Tag(name = "Results", description = "Marks entry, marksheets and ranked results")
public class PapersToMarkController {

    private final PapersToMarkService papersToMark;

    public PapersToMarkController(PapersToMarkService papersToMark) {
        this.papersToMark = papersToMark;
    }

    @GetMapping("/my-papers")
    @PreAuthorize("hasAuthority('marks:enter')")
    @Operation(summary = "The caller's own papers still taking marks, with how many students have a mark")
    public ResponseEntity<List<PaperToMark>> mine() {
        return ResponseEntity.ok(papersToMark.mine());
    }
}
