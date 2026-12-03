package com.schoolmanagement.ai;

import com.schoolmanagement.ai.dto.AiDtos.StudentHelpRequest;
import com.schoolmanagement.ai.dto.AiDtos.StudentHelpRequest.Kind;
import com.schoolmanagement.ai.dto.AiDtos.StudyAnswer;
import com.schoolmanagement.ai.provider.AiRequest;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

/**
 * The student study helper (owner, 2026-11-28): explain a topic, practice questions, or a revision plan.
 *
 * <p>Only the question the student types is sent. It is given no student record, no name and no earlier messages,
 * and nothing is stored but the usage count (portal, feature, outcome, date). No profile of anyone is built. The
 * school switches it on under AI in the menu; it is off by default. At most {@value StudyHelperDailyLimit#PER_DAY}
 * answered questions per student a day, counted in memory only ({@link StudyHelperDailyLimit}). The screen shows
 * "AI can make mistakes. Check with your teacher."
 */
@Service
public class AiStudentService {

    private static final String RULES = " You are a study helper for a school student in India. Help only with school"
            + " studies. If the question is not about studies, kindly say you can only help with studies. Never ask"
            + " for or mention personal details such as names, phone numbers, addresses or photos. Keep it short,"
            + " simple and kind, suited to a school student. Plain text only: no Markdown, no tables."
            + " End by suggesting the student checks with their teacher.";

    private final AiService ai;
    private final StudyHelperDailyLimit daily;
    private final CurrentUser currentUser;
    private final SchoolClock clock;

    public AiStudentService(AiService ai, StudyHelperDailyLimit daily, CurrentUser currentUser, SchoolClock clock) {
        this.ai = ai;
        this.daily = daily;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    public StudyAnswer help(StudentHelpRequest request) {
        Long schoolId = TenantContext.require();
        Long userId = currentUser.id();
        LocalDate today = clock.today();
        if (!daily.allowed(schoolId, userId, today)) {
            throw AiException.studentDailyLimit(StudyHelperDailyLimit.PER_DAY);
        }
        String question = request.question().trim();
        AiFeature feature = switch (request.kind()) {
            case EXPLAIN -> AiFeature.EXPLAIN;
            case PRACTICE -> AiFeature.PRACTICE;
            case REVISION_PLAN -> AiFeature.REVISION_PLAN;
        };
        String text = ai.complete(feature, new AiRequest(system(request.kind()), question, 900, sample(request.kind())));
        daily.count(schoolId, userId, today);
        return new StudyAnswer(text);
    }

    private static String system(Kind kind) {
        return switch (kind) {
            case EXPLAIN -> "Explain the topic step by step with one everyday example." + RULES;
            case PRACTICE -> "Write five practice questions on the topic, from easy to harder, then the answers"
                    + " under a line 'Answers'." + RULES;
            case REVISION_PLAN -> "Write a short day-by-day revision plan for the topic or exam the student names,"
                    + " with one small task a day." + RULES;
        };
    }

    private static String sample(Kind kind) {
        String note = "(Sample answer: your school has not added its AI key yet.)\n\n";
        return note + switch (kind) {
            case EXPLAIN -> "Here is the idea in small steps, with an example from daily life. Check with your teacher.";
            case PRACTICE -> "1. An easy question.\n2. A slightly harder one.\n3. A thinking question.\n\nAnswers\n"
                    + "1. ...\n2. ...\n3. ...\n\nCheck with your teacher.";
            case REVISION_PLAN -> "Day 1: Read the chapter.\nDay 2: Make short notes.\nDay 3: Practise questions.\n"
                    + "Check with your teacher.";
        };
    }
}
