package com.schoolmanagement.ai;

import com.schoolmanagement.ai.provider.AiRequest;
import com.schoolmanagement.exams.ClassTeacherRemarkService;
import com.schoolmanagement.exams.ResultService;
import com.schoolmanagement.exams.dto.StudentResultResponse;
import com.schoolmanagement.exams.dto.SubjectResultResponse;
import com.schoolmanagement.people.student.Student;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Report card remarks (owner, 2026-11-07). Only subject names, marks and
 * grades go to the AI, with the student called "Student A": never a name,
 * a phone number or an address. The app puts the first name back in the
 * answer, and the class teacher reads and edits it before pressing Save.
 */
@Service
public class AiRemarksService {

    /** How the student is called in everything sent, and in the answer until the name goes back. */
    static final String MASK = "Student A";
    private static final int MAX_LENGTH = 600;

    private final AiService ai;
    private final ClassTeacherRemarkService remarks;
    private final ResultService results;

    public AiRemarksService(AiService ai, ClassTeacherRemarkService remarks, ResultService results) {
        this.ai = ai;
        this.remarks = remarks;
        this.results = results;
    }

    /** A suggested remark for one student; nothing is saved. */
    public String suggest(java.util.UUID examId, java.util.UUID studentId) {
        Student student = remarks.requireCanWrite(examId, studentId);
        StudentResultResponse result = results.studentResult(examId, studentId);
        String system = """
                You are a class teacher at a school in India, writing the remark on a report card.
                Write 2 or 3 short sentences, at most 45 words, in simple English a parent can read.
                Call the student only "%s". Never use he, she, his, her or him.
                Be warm, honest and encouraging: name a strength shown by the marks, and one subject to work on.
                Do not quote marks or percentages. Do not add anything the marks do not show.
                Answer with the remark only.""".formatted(MASK);
        String reply = ai.complete(AiFeature.REMARKS,
                new AiRequest(system, masked(result), false, 200, simulated(result)));
        return withName(reply, student.getFirstName());
    }

    /** The marks with no name in them. Package-private for the tests. */
    static String masked(StudentResultResponse r) {
        StringBuilder text = new StringBuilder(MASK).append(", ").append(r.examName()).append('\n');
        for (SubjectResultResponse s : r.subjects()) {
            text.append(s.subjectName()).append(": ");
            if (s.absent()) {
                text.append("absent");
            } else if (s.marksObtained() == null) {
                text.append("no marks yet");
            } else {
                text.append(s.marksObtained()).append(" out of ").append(s.maxMarks());
                if (s.grade() != null && !s.grade().isBlank()) {
                    text.append(", grade ").append(s.grade());
                }
                if (Boolean.FALSE.equals(s.passed())) {
                    text.append(", below the pass mark");
                }
            }
            text.append('\n');
        }
        text.append("Overall: ").append(r.percentage()).append('%');
        if (r.grade() != null && !r.grade().isBlank()) {
            text.append(", grade ").append(r.grade());
        }
        text.append(r.passed() ? ", passed" : ", not passed");
        return text.toString();
    }

    /** "Student A" back to the first name; quotes and a trailing label dropped. Package-private for the tests. */
    static String withName(String reply, String firstName) {
        String name = firstName == null || firstName.isBlank() ? "The student" : firstName.strip();
        String text = reply.strip().replaceAll("^[\"'“”]+|[\"'“”]+$", "").replace(MASK, name).strip();
        return text.length() > MAX_LENGTH ? text.substring(0, MAX_LENGTH).strip() : text;
    }

    /** What the simulated provider answers: built from the marks, so the screens can be tried for free. */
    private static String simulated(StudentResultResponse r) {
        List<SubjectResultResponse> marked = r.subjects().stream()
                .filter(s -> !s.absent() && s.percentage() != null).toList();
        Optional<SubjectResultResponse> best = marked.stream().max(Comparator.comparing(s -> new BigDecimal(s.percentage())));
        Optional<SubjectResultResponse> weakest = marked.stream().min(Comparator.comparing(s -> new BigDecimal(s.percentage())));
        if (best.isEmpty()) {
            return MASK + " has no marks in this exam yet.";
        }
        String strength = MASK + " works steadily and does well in " + best.get().subjectName() + ".";
        String next = weakest.isPresent() && !weakest.get().subjectId().equals(best.get().subjectId())
                ? " With more practice in " + weakest.get().subjectName() + ", " + MASK + " can do even better."
                : " " + MASK + " should keep up the good work.";
        return strength + next;
    }
}
