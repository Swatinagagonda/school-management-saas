package com.schoolmanagement.ai;

import com.schoolmanagement.ai.dto.AiDtos.PrincipalAnswer;
import com.schoolmanagement.ai.dto.AiDtos.PrincipalAnswer.Fact;
import com.schoolmanagement.ai.dto.AiDtos.PrincipalQuestion;
import com.schoolmanagement.ai.provider.AiRequest;
import com.schoolmanagement.attendance.staff.StaffAttendanceStatus;
import com.schoolmanagement.attendance.staff.StaffCheckinService;
import com.schoolmanagement.attendance.staff.dto.StaffDayBoard;
import com.schoolmanagement.dashboard.DashboardFiguresService;
import com.schoolmanagement.dashboard.dto.ClassBoard;
import com.schoolmanagement.dashboard.dto.MoneyFigures;
import com.schoolmanagement.dashboard.dto.PeopleFigures;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The principal's daily summary and fixed questions (owner, 2026-11-28). Read-only.
 *
 * <p>The server works out every number from the dashboard's own figures; the AI only puts them into a few plain
 * sentences. No person's name is sent: students and staff are counted, and a section is named only as its class
 * and section ("Class 5 - A"). The numbers are shown next to the AI's words, so the principal can check them.
 */
@Service
public class AiPrincipalService {

    private static final String SYSTEM = "You write for a school principal in India. Answer the question in two to"
            + " four short, plain sentences using ONLY the facts given. Never invent or estimate a number, never add"
            + " names, and say plainly when a fact shows a problem (for example sections with no attendance marked)."
            + " Plain text only: no Markdown, no lists, no headings. Do not mention AI.";

    private final AiService ai;
    private final DashboardFiguresService figures;
    private final StaffCheckinService staffAttendance;

    public AiPrincipalService(AiService ai, DashboardFiguresService figures, StaffCheckinService staffAttendance) {
        this.ai = ai;
        this.figures = figures;
        this.staffAttendance = staffAttendance;
    }

    /** The daily summary card: every fact, phrased together. */
    public PrincipalAnswer summary() {
        List<Fact> facts = new ArrayList<>();
        facts.addAll(attendance());
        facts.addAll(notMarked());
        facts.addAll(staffToday());
        facts.addAll(fees());
        facts.addAll(dues());
        return answer(AiFeature.DAILY_SUMMARY, "Give me today's summary of the school.", facts);
    }

    /** One of the fixed questions. Nothing else can be asked here. */
    public PrincipalAnswer ask(PrincipalQuestion question) {
        List<Fact> facts = switch (question) {
            case ATTENDANCE_TODAY -> attendance();
            case NOT_MARKED -> notMarked();
            case STAFF_TODAY -> staffToday();
            case FEES_COLLECTED -> fees();
            case FEES_OWED -> dues();
            case STRENGTH -> strength();
        };
        return answer(AiFeature.PRINCIPAL_QUESTION, question.text(), facts);
    }

    // =====================================================================

    private PrincipalAnswer answer(AiFeature feature, String question, List<Fact> facts) {
        String given = facts.stream().map(f -> f.label() + ": " + f.value()).collect(Collectors.joining("\n"));
        String text = ai.complete(feature, new AiRequest(SYSTEM, "Question: " + question + "\nFacts:\n" + given, 400,
                "(Sample answer: add the school's AI key under AI in the menu for real wording.) "
                        + facts.stream().map(f -> f.label() + " " + f.value()).collect(Collectors.joining("; ")) + "."));
        return new PrincipalAnswer(question, text, facts);
    }

    private List<Fact> attendance() {
        ClassBoard.Totals t = figures.classes(null).totals();
        List<Fact> facts = new ArrayList<>(List.of(
                new Fact("Students on roll", String.valueOf(t.strength())),
                new Fact("Students present today", String.valueOf(t.present())),
                new Fact("Students absent today", String.valueOf(t.absent())),
                new Fact("Students on leave today", String.valueOf(t.leave()))));
        long marked = t.strength() - t.notMarked();
        if (marked > 0) {
            facts.add(new Fact("Attendance of those marked", Math.round(100.0 * t.present() / marked) + "%"));
        }
        return facts;
    }

    private List<Fact> notMarked() {
        List<ClassBoard.Row> missing = figures.classes(null).rows().stream()
                .filter(r -> r.strength() > 0 && r.notMarked() == r.strength())
                .sorted(Comparator.comparing(ClassBoard.Row::className).thenComparing(ClassBoard.Row::sectionName))
                .toList();
        return List.of(
                new Fact("Sections with no attendance marked yet", String.valueOf(missing.size())),
                new Fact("Those sections", missing.isEmpty() ? "none"
                        : missing.stream().map(r -> r.className() + " - " + r.sectionName()).collect(Collectors.joining(", "))));
    }

    private List<Fact> staffToday() {
        StaffDayBoard board = staffAttendance.board(null);
        return List.of(
                new Fact("Staff in school today", String.valueOf(board.atSchool())),
                new Fact("Staff late today", String.valueOf(count(board, StaffAttendanceStatus.LATE))),
                new Fact("Staff absent today", String.valueOf(count(board, StaffAttendanceStatus.ABSENT))),
                new Fact("Staff on leave today", String.valueOf(count(board, StaffAttendanceStatus.LEAVE))),
                new Fact("Staff not marked yet", String.valueOf(board.notMarked())));
    }

    private List<Fact> fees() {
        MoneyFigures money = figures.money();
        return List.of(
                new Fact("Fees collected today", rupees(money.income().today())),
                new Fact("Fees collected this month", rupees(money.income().month())),
                new Fact("Expenses this month", rupees(money.expenses().month())));
    }

    private List<Fact> dues() {
        MoneyFigures money = figures.money();
        return List.of(
                new Fact("Fees still owed", rupees(money.outstanding())),
                new Fact("Invoices not fully paid", String.valueOf(money.unpaidInvoices())));
    }

    private List<Fact> strength() {
        PeopleFigures.Students students = figures.students();
        PeopleFigures.Staff staff = figures.staff();
        return List.of(
                new Fact("Active students", String.valueOf(students.total())),
                new Fact("Boys", String.valueOf(students.boys())),
                new Fact("Girls", String.valueOf(students.girls())),
                new Fact("Active staff", String.valueOf(staff.total())));
    }

    private static long count(StaffDayBoard board, StaffAttendanceStatus status) {
        return board.staff().stream().filter(e -> e.status() == status).count();
    }

    private static String rupees(String amount) {
        return "Rs " + (amount == null ? "0.00" : amount);
    }
}
