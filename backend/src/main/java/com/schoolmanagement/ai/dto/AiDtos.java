package com.schoolmanagement.ai.dto;

import com.schoolmanagement.ai.AiSettings;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public final class AiDtos {

    private AiDtos() {
    }

    /**
     * What any signed-in screen needs to know: whether to show its AI buttons. {@code staffOn} is for the teacher and
     * principal tools, {@code studentHelperOn} for the study helper. {@code simulated} means sample answers.
     */
    public record AiStatus(boolean inPlan, boolean staffOn, boolean studentHelperOn, boolean simulated, int remaining) {
    }

    /** Settings › AI for the school admin. The key is never sent back: only whether one is saved and its last 4. */
    public record AiSettingsView(boolean inPlan, boolean enabled, AiSettings.Mode mode, boolean keySaved,
                                 String keyLast4, boolean keyStorageReady, String model, boolean studentHelperOn,
                                 int monthlyLimit, int usedThisMonth, List<PortalUse> usage) {
    }

    /** This month's requests from one portal. Counts only: no user, no text. */
    public record PortalUse(String portal, int ok, int failed, int blocked, int refused) {
    }

    /** A blank {@code apiKey} keeps the saved one; {@code removeKey} forgets it and goes back to sample answers. */
    public record AiSettingsRequest(
            @NotNull Boolean enabled,
            @NotNull AiSettings.Mode mode,
            @NotNull Boolean studentHelperOn,
            @NotNull @Min(0) @Max(100000) Integer monthlyLimit,
            @Size(max = 300) String apiKey,
            Boolean removeKey) {
    }

    // ---- Teacher

    /** A draft from only the class, the subject and the topic. {@code count} is for questions and MCQs. */
    public record TeacherDraftRequest(
            @NotNull Kind kind,
            @NotNull UUID classId,
            @NotNull UUID subjectId,
            @NotBlank(message = "Write the topic") @Size(max = 200, message = "Keep the topic under 200 characters") String topic,
            @Min(1) @Max(30) Integer count) {

        public enum Kind { QUESTIONS, MCQ, HOMEWORK, LESSON_PLAN }
    }

    /** The draft, for the teacher to edit. Nothing is saved until the teacher saves it into Homework. */
    public record TeacherDraft(TeacherDraftRequest.Kind kind, String className, String subjectName, String topic,
                               String text) {
    }

    // ---- Principal

    /** The fixed, read-only questions. Nothing else can be asked. */
    public enum PrincipalQuestion {
        ATTENDANCE_TODAY("How is student attendance today?"),
        NOT_MARKED("Which sections have not marked attendance yet?"),
        STAFF_TODAY("How many staff are in school today?"),
        FEES_COLLECTED("How much fee came in today and this month?"),
        FEES_OWED("How much fee is still owed?"),
        STRENGTH("How many students and staff do we have?");

        private final String text;

        PrincipalQuestion(String text) {
            this.text = text;
        }

        public String text() {
            return text;
        }
    }

    public record PrincipalAskRequest(@NotNull PrincipalQuestion question) {
    }

    /** The AI's words and the server's numbers behind them, shown together so they can be checked. */
    public record PrincipalAnswer(String question, String text, List<Fact> facts) {

        public record Fact(String label, String value) {
        }
    }

    /** A fixed question as the screen lists it. */
    public record PrincipalQuestionOption(PrincipalQuestion id, String text) {
    }

    // ---- Student

    /** Only the typed question is sent: no name, no record, no earlier messages. */
    public record StudentHelpRequest(
            @NotNull Kind kind,
            @NotBlank(message = "Type your question") @Size(max = 500, message = "Keep it under 500 characters") String question) {

        public enum Kind { EXPLAIN, PRACTICE, REVISION_PLAN }
    }

    /** The answer. It is not stored anywhere. */
    public record StudyAnswer(String text) {
    }
}
