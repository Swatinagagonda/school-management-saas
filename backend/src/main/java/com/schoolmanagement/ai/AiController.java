package com.schoolmanagement.ai;

import com.schoolmanagement.ai.dto.AiDtos.AiSettingsRequest;
import com.schoolmanagement.ai.dto.AiDtos.AiSettingsView;
import com.schoolmanagement.ai.dto.AiDtos.AiStatus;
import com.schoolmanagement.ai.dto.AiDtos.PrincipalAnswer;
import com.schoolmanagement.ai.dto.AiDtos.PrincipalAskRequest;
import com.schoolmanagement.ai.dto.AiDtos.PrincipalQuestion;
import com.schoolmanagement.ai.dto.AiDtos.PrincipalQuestionOption;
import com.schoolmanagement.ai.dto.AiDtos.StudentHelpRequest;
import com.schoolmanagement.ai.dto.AiDtos.StudyAnswer;
import com.schoolmanagement.ai.dto.AiDtos.TeacherDraft;
import com.schoolmanagement.ai.dto.AiDtos.TeacherDraftRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

/** Whether the AI buttons show, and the AI page for the school admin (ai:configure, switched by the principal under Admin access). */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "AI", description = "Teacher, Principal and Student portals only; a usage record with no user and no text")
public class AiController {

    private final AiService ai;
    private final AiTeacherService teacher;
    private final AiPrincipalService principal;
    private final AiStudentService student;

    public AiController(AiService ai, AiTeacherService teacher, AiPrincipalService principal, AiStudentService student) {
        this.ai = ai;
        this.teacher = teacher;
        this.principal = principal;
        this.student = student;
    }

    @PostMapping("/ai/student/help")
    @PreAuthorize("hasAuthority('portal:student')")
    @Operation(summary = "The study helper: only the typed question is sent; no name, no records, no history kept")
    public StudyAnswer studentHelp(@Valid @RequestBody StudentHelpRequest request) {
        return student.help(request);
    }

    @PostMapping("/ai/principal/summary")
    @PreAuthorize("hasAuthority('dashboard:principal')")
    @Operation(summary = "Today's summary: the server's numbers, phrased by the AI. No names are sent")
    public PrincipalAnswer principalSummary() {
        return principal.summary();
    }

    @GetMapping("/ai/principal/questions")
    @PreAuthorize("hasAuthority('dashboard:principal')")
    @Operation(summary = "The fixed list of read-only questions")
    public List<PrincipalQuestionOption> principalQuestions() {
        return Arrays.stream(PrincipalQuestion.values()).map(q -> new PrincipalQuestionOption(q, q.text())).toList();
    }

    @PostMapping("/ai/principal/ask")
    @PreAuthorize("hasAuthority('dashboard:principal')")
    @Operation(summary = "One fixed question: the server's numbers, phrased by the AI. No names are sent")
    public PrincipalAnswer principalAsk(@Valid @RequestBody PrincipalAskRequest request) {
        return principal.ask(request.question());
    }

    @PostMapping("/ai/teacher/draft")
    @PreAuthorize("hasAuthority('homework:post')")
    @Operation(summary = "Questions, MCQs with an answer key, homework or a lesson plan from only the class, subject and topic. Saves nothing")
    public TeacherDraft teacherDraft(@Valid @RequestBody TeacherDraftRequest request) {
        return teacher.draft(request);
    }

    @GetMapping("/ai/status")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Whether the AI buttons show, and how many requests are left this month")
    public AiStatus status() {
        return ai.status();
    }

    @GetMapping("/settings/ai")
    @PreAuthorize("hasAuthority('ai:configure')")
    @Operation(summary = "The school's AI settings and this month's use per portal (the key is never sent back)")
    public AiSettingsView settings() {
        return ai.settings();
    }

    @PutMapping("/settings/ai")
    @PreAuthorize("hasAuthority('ai:configure')")
    @Operation(summary = "Switch AI and the student helper on or off, save or remove the key, set the monthly limit")
    public AiSettingsView change(@Valid @RequestBody AiSettingsRequest request) {
        return ai.change(request);
    }
}
