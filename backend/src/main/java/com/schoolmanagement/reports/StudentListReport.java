package com.schoolmanagement.reports;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.people.student.StudentStatus;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.reports.dto.ReportColumn;
import com.schoolmanagement.reports.dto.ReportDefinition;
import com.schoolmanagement.reports.dto.ReportParameterSpec;
import com.schoolmanagement.reports.dto.SummaryItem;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Every student on the books, with the class they are in (DSH-7).
 *
 * <p>The one report that is genuinely unbounded -- it has a row per student
 * and no date range to shrink it -- so it streams. See {@code CsvRowSink} and
 * {@code StudentRepository.streamForReport} for the two halves of that.
 */
@Component
class StudentListReport implements Report {

    private static final List<ReportColumn> COLUMNS = List.of(
            ReportColumn.text("Admission No"),
            ReportColumn.text("Name"),
            ReportColumn.text("Class"),
            ReportColumn.text("Section"),
            ReportColumn.text("Roll No"),
            ReportColumn.text("Gender"),
            ReportColumn.text("Status"),
            ReportColumn.text("Phone"),
            ReportColumn.text("Admitted On"));

    private final StudentRepository students;
    private final AcademicStructureService academics;

    StudentListReport(StudentRepository students, AcademicStructureService academics) {
        this.students = students;
        this.academics = academics;
    }

    @Override
    public ReportDefinition definition() {
        return new ReportDefinition(
                "students",
                "Student list",
                "Every student with their class, section and contact number.",
                ReportDefinition.Category.ACADEMIC,
                "report:academic",
                List.of(ReportParameterSpec.optional(
                        "status", "Status", ReportParameterSpec.Kind.STUDENT_STATUS,
                        "Leave blank to include every student, whatever their status.")));
    }

    @Override
    public List<ReportColumn> columns() {
        return COLUMNS;
    }

    @Override
    public void produce(ReportParameters parameters, RowSink sink) {
        StudentStatus status = parameters.optionalEnum("status", StudentStatus.class);
        AcademicSession session = academics.requireCurrentSession();

        sink.summary(List.of(new SummaryItem("Session", session.getName())));

        // try-with-resources: an unclosed stream keeps a cursor and a JDBC
        // statement open for the life of the transaction.
        try (Stream<Object[]> rows = students.streamForReport(session.getId())) {
            rows.forEach(row -> {
                StudentStatus rowStatus = (StudentStatus) row[4];

                // Filtered here rather than in SQL because the query is shared
                // with the unfiltered run and a nullable enum parameter in
                // JPQL costs more clarity than this costs rows.
                if (status != null && rowStatus != status) {
                    return;
                }
                sink.row(toCells(row, rowStatus));
            });
        }
    }

    private List<String> toCells(Object[] row, StudentStatus status) {
        String firstName = (String) row[1];
        String lastName = (String) row[2];
        Object gender = row[3];
        LocalDate admitted = (LocalDate) row[5];

        List<String> cells = new ArrayList<>(COLUMNS.size());
        cells.add(text(row[0]));
        cells.add(fullName(firstName, lastName));
        // Null class and section are not missing data: they are a student who
        // has been admitted but not yet placed. A dash says that; an empty
        // cell looks like an export that failed.
        cells.add(dash(row[7]));
        cells.add(dash(row[8]));
        cells.add(dash(row[9]));
        cells.add(dash(gender));
        cells.add(status.name());
        cells.add(dash(row[6]));
        cells.add(admitted == null ? "-" : admitted.toString());
        return cells;
    }

    private String fullName(String firstName, String lastName) {
        return lastName == null || lastName.isBlank()
                ? String.valueOf(firstName)
                : firstName + " " + lastName;
    }

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private String dash(Object value) {
        String text = text(value);
        return text.isBlank() ? "-" : text;
    }
}
