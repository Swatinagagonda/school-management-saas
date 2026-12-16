package com.schoolmanagement.people.hiring;

import com.schoolmanagement.people.hiring.HiringQuestionService.PostView;
import com.schoolmanagement.people.hiring.HiringQuestionService.QuestionRequest;
import com.schoolmanagement.people.hiring.HiringQuestionService.QuestionView;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** The interview question bank, step Q1, behind hiring:manage (owner, 2026-12-16). */
@RestController
@RequestMapping("/api/v1/hiring/questions")
@PreAuthorize("hasAuthority('hiring:manage')")
public class HiringQuestionController {

    private final HiringQuestionService service;

    public HiringQuestionController(HiringQuestionService service) {
        this.service = service;
    }

    @GetMapping("/posts")
    @Operation(summary = "Posts with questions, and posts candidates applied for")
    public List<PostView> posts() {
        return service.posts();
    }

    @GetMapping
    @Operation(summary = "The questions for one post")
    public List<QuestionView> list(@RequestParam String post) {
        return service.list(post);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a question")
    public QuestionView add(@Valid @RequestBody QuestionRequest request) {
        return service.add(request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Change a question (with the version seen)")
    public QuestionView update(@PathVariable UUID id, @Valid @RequestBody QuestionRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove a question (with the version seen)")
    public void delete(@PathVariable UUID id, @RequestParam Long version) {
        service.delete(id, version);
    }
}
