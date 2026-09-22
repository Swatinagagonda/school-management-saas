package com.schoolmanagement.reports;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.schoolclass.SchoolClass;
import com.schoolmanagement.attendance.AttendanceRecordRepository;
import com.schoolmanagement.attendance.AttendanceStatus;
import com.schoolmanagement.people.enrollment.Enrollment;
import com.schoolmanagement.people.enrollment.EnrollmentRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.reports.dto.ReportColumn;
import com.schoolmanagement.reports.dto.ReportDefinition;
import com.schoolmanagement.reports.dto.ReportParameterSpec;
import com.schoolmanagement.reports.dto.SummaryItem;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Attendance per student over a date range, as a percentage (DSH-7).
 *
 * <h2>The percentage is not computed here</h2>
 *
 * <p>What a day is worth, and whether it counts at all, is decided by
 * {@link AttendanceStatus}: a late arrival is a full day, a half day is 0.5,
 * and an excused absence is removed from <em>both</em> sides of the fraction
 * so that authorised leave neither rewards nor punishes. This class sums
 * counts and applies those methods. Writing the arithmetic out again -- in SQL
 * or here -- would be a second copy of a policy that has one owner.
 *
 * <h2>It is driven by the roster, not by the records</h2>
 *
 * <p>Rows come from who is enrolled, then attendance is attached. Driving it
 * the other way would list only students who have been marked at least once,
 * so a child whose register was never taken would vanish from the report that
 * exists to notice exactly that. They appear with zero days counted instead.
 */
@Component
class AttendanceSummaryReport implements Report {

    private static final List<ReportColumn> COLUMNS = List.of(
            ReportColumn.text("Admission No"),
            ReportColumn.text("Student"),
            ReportColumn.text("Class"),
            ReportColumn.text("Section"),
            ReportColumn.number("Present"),
            ReportColumn.number("Absent"),
            ReportColumn.number("Late"),
            ReportColumn.number("Half Day"),
            ReportColumn.number("Excused"),
            ReportColumn.number("Days Counted"),
            ReportColumn.number("Attendance %"));

    private final EnrollmentRepository enrollments;
    private final AttendanceRecordRepository attendance;
    private final AcademicStructureService academics;

    AttendanceSummaryReport(EnrollmentRepository enrollments,
                            AttendanceRecordRepository attendance,
                            AcademicStructureService academics) {
        this.enrollments = enrollments;
        this.attendance = attendance;
        this.academics = academics;
    }

    @Override
    public ReportDefinition definition() {
        return new ReportDefinition(
                "attendance-summary",
                "Attendance summary",
                "Days present, absent and late per student, with a percentage.",
                ReportDefinition.Category.ACADEMIC,
                "report:academic",
                List.of(
                        ReportParameterSpec.required(
                                "from", "From", ReportParameterSpec.Kind.DATE, null),
                        ReportParameterSpec.required(
                                "to", "To", ReportParameterSpec.Kind.DATE, null),
                        ReportParameterSpec.optional(
                                "classId", "Class", ReportParameterSpec.Kind.CLASS,
                                "Leave blank for the whole school.")));
    }

    @Override
    public List<ReportColumn> columns() {
        return COLUMNS;
    }

    @Override
    public void produce(ReportParameters parameters, RowSink sink) {
        LocalDate from = parameters.requiredDate("from");
        LocalDate to = parameters.requiredDate("to");
        parameters.requireOrderedRange(from, to);

        UUID classId = parameters.optionalId("classId");
        SchoolClass schoolClass = classId == null ? null : academics.findClass(classId);
        AcademicSession session = academics.requireCurrentSession();

        // Two queries for the whole report, whatever the size of the school:
        // the roster, and one grouped tally.
        List<Enrollment> roster = enrollments.findEnrolledInSession(session.getId());
        Map<Long, Map<AttendanceStatus, Long>> tally = tally(from, to);

        sink.summary(List.of(
                new SummaryItem("From", from.toString()),
                new SummaryItem("To", to.toString()),
                new SummaryItem("Class",
                        schoolClass == null ? "All classes" : schoolClass.getName())));

        for (Enrollment enrollment : roster) {
            if (schoolClass != null
                    && !enrollment.getSchoolClass().getId().equals(schoolClass.getId())) {
                continue;
            }
            sink.row(toCells(enrollment,
                    tally.getOrDefault(enrollment.getStudent().getId(), Map.of())));
        }
    }

    private Map<Long, Map<AttendanceStatus, Long>> tally(LocalDate from, LocalDate to) {
        Map<Long, Map<AttendanceStatus, Long>> byStudent = new HashMap<>();

        for (Object[] row : attendance.tallyByStudentAndStatusBetween(from, to)) {
            Long studentId = (Long) row[0];
            AttendanceStatus status = (AttendanceStatus) row[1];
            Long count = (Long) row[2];

            byStudent.computeIfAbsent(studentId, key -> new EnumMap<>(AttendanceStatus.class))
                    .put(status, count);
        }
        return byStudent;
    }

    private List<String> toCells(Enrollment enrollment, Map<AttendanceStatus, Long> counts) {
        double weighted = 0;
        long counted = 0;

        for (AttendanceStatus status : AttendanceStatus.values()) {
            long days = counts.getOrDefault(status, 0L);
            if (days == 0) {
                continue;
            }
            weighted += status.attendanceWeight() * days;
            if (status.countsTowardsTotal()) {
                counted += days;
            }
        }

        List<String> cells = new ArrayList<>(COLUMNS.size());
        cells.add(dash(enrollment.getStudent().getAdmissionNumber()));
        cells.add(enrollment.getStudent().fullName());
        cells.add(dash(enrollment.getSchoolClass().getName()));
        cells.add(enrollment.getSection() == null ? "-" : enrollment.getSection().getName());
        cells.add(String.valueOf(counts.getOrDefault(AttendanceStatus.PRESENT, 0L)));
        cells.add(String.valueOf(counts.getOrDefault(AttendanceStatus.ABSENT, 0L)));
        cells.add(String.valueOf(counts.getOrDefault(AttendanceStatus.LATE, 0L)));
        cells.add(String.valueOf(counts.getOrDefault(AttendanceStatus.HALF_DAY, 0L)));
        cells.add(String.valueOf(counts.getOrDefault(AttendanceStatus.EXCUSED, 0L)));
        cells.add(String.valueOf(counted));
        cells.add(percentage(weighted, counted));
        return cells;
    }

    /**
     * The percentage, or a dash when nothing counts towards it.
     *
     * <p>Zero days counted is not zero per cent. It happens when the register
     * was never taken, or when every day in the range was excused, and
     * printing "0.00" there would read as a child who never attended --
     * defaming the student and hiding the actual problem, which is a missing
     * register.
     */
    private String percentage(double weighted, long counted) {
        if (counted == 0) {
            return "-";
        }
        return BigDecimal.valueOf(weighted * 100.0 / counted)
                .setScale(2, RoundingMode.HALF_UP)
                .toPlainString();
    }

    private String dash(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }
}
