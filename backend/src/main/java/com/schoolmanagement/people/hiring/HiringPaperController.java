package com.schoolmanagement.people.hiring;

import com.schoolmanagement.people.hiring.HiringPaperService.PaperView;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

/** Uploaded question papers, behind hiring:manage (owner, 2026-12-17, V90). */
@RestController
@RequestMapping("/api/v1/hiring/question-papers")
@PreAuthorize("hasAuthority('hiring:manage')")
public class HiringPaperController {

    private final HiringPaperService service;

    public HiringPaperController(HiringPaperService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "The question papers for one post, newest first")
    public List<PaperView> list(@RequestParam String post) {
        return service.list(post);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Upload a question paper: a PDF, Word .docx, or JPG/PNG photo, up to 10 MB")
    public PaperView upload(@RequestParam String post, @RequestParam String title,
                            @RequestParam("file") MultipartFile file) throws IOException {
        return service.upload(post, title, file.getOriginalFilename(), file.getBytes());
    }

    @GetMapping("/{id}/file")
    @Operation(summary = "The paper's file, as a download")
    public ResponseEntity<byte[]> file(@PathVariable UUID id) {
        return HiringResumeService.send(service.file(id));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove a question paper (with the version seen)")
    public void remove(@PathVariable UUID id, @RequestParam Long version) {
        service.remove(id, version);
    }
}
