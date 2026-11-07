package com.schoolmanagement.ai;

import com.schoolmanagement.exams.ResultOutcome;
import com.schoolmanagement.exams.dto.StudentResultResponse;
import com.schoolmanagement.exams.dto.SubjectResultResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** What leaves for a remark, and how the name comes back (owner, 2026-11-07). */
@DisplayName("AI report card remarks")
class AiRemarksServiceTest {

    private static final StudentResultResponse RESULT = new StudentResultResponse(
            UUID.randomUUID(), "Ananya Sharma", "ADM-2026-000014", "Class 5", "A", "Unit Test 1",
            List.of(
                    subject("Mathematics", "92", "100", false, true, "92.00", "A1", "Very good; Ananya should keep it up"),
                    subject("English", "48", "100", false, true, "48.00", "C2", null),
                    subject("Science", null, "100", true, null, null, null, null)),
            "140", "200", "70.00", "B1", true, ResultOutcome.PASS, 2, 0, 1, 3, 4, 32, true);

    private static SubjectResultResponse subject(String name, String marks, String max, boolean absent, Boolean passed,
                                                 String percentage, String grade, String remarks) {
        return new SubjectResultResponse(UUID.randomUUID(), name, null, max, "33", marks, absent, passed, percentage,
                grade, remarks);
    }

    @Test
    @DisplayName("only subject names, marks and grades go: no name, no admission number, no teacher's notes")
    void masked() {
        String sent = AiRemarksService.masked(RESULT);
        assertThat(sent).startsWith("Student A, Unit Test 1")
                .contains("Mathematics: 92 out of 100, grade A1")
                .contains("Science: absent")
                .contains("Overall: 70.00%, grade B1, passed")
                .doesNotContain("Ananya", "Sharma", "ADM-2026", "keep it up", "Class 5");
    }

    @Test
    @DisplayName("the first name goes back in place of Student A; quotes are dropped")
    void nameBack() {
        assertThat(AiRemarksService.withName("\"Student A works hard. Student A's English can improve.\"", "Ananya"))
                .isEqualTo("Ananya works hard. Ananya's English can improve.");
        assertThat(AiRemarksService.withName("Student A is attentive.", " ")).isEqualTo("The student is attentive.");
    }
}
