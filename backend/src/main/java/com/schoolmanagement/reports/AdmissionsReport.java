package com.schoolmanagement.reports;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.reports.dto.ReportColumn;
import com.schoolmanagement.reports.dto.ReportDefinition;
import com.schoolmanagement.reports.dto.ReportParameterSpec;
import com.schoolmanagement.reports.dto.SummaryItem;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

import static com.schoolmanagement.reports.ReportCells.dash;

/**
 * Students admitted over a period, by admission date: the reference's
 * "admission date report", with where each was placed and a parent's phone.
 */
@Component
class AdmissionsReport implements Report {

    private static final List<ReportColumn> COLUMNS = List.of(
            ReportColumn.text("Admission No"),
            ReportColumn.text("Name"),
            ReportColumn.text("Gender"),
            ReportColumn.text("Date of Birth"),
            ReportColumn.text("Class"),
            ReportColumn.text("Section"),
            ReportColumn.text("Admitted On"),
            ReportColumn.text("Previous School"),
            ReportColumn.text("Parent Phone"));

    private final StudentRepository students;
    private final AcademicStructureService academics;

    AdmissionsReport(StudentRepository students, AcademicStructureService academics) {
        this.students = students;
        this.academics = academics;
    }

    @Override
    public ReportDefinition definition() {
        return new ReportDefinition(
                "admissions",
                "Admissions",
                "Students admitted over a period, with their class and a parent's phone.",
                ReportDefinition.Category.ACADEMIC,
                "report:academic",
                List.of(
                        ReportParameterSpec.required("from", "Admitted from", ReportParameterSpec.Kind.DATE, null),
                        ReportParameterSpec.required("to", "Admitted to", ReportParameterSpec.Kind.DATE, null)));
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
        AcademicSession session = academics.requireCurrentSession();

        // A student with two primary guardians on file would appear twice;
        // the first row per admission number is kept.
        java.util.Set<String> seen = new java.util.HashSet<>();
        List<Object[]> rows = students.findAdmittedBetween(session.getId(), from, to).stream()
                .filter(row -> seen.add((String) row[0]))
                .toList();

        long boys = rows.stream().filter(r -> r[3] == Gender.MALE).count();
        long girls = rows.stream().filter(r -> r[3] == Gender.FEMALE).count();
        sink.summary(List.of(
                new SummaryItem("Admitted", String.valueOf(rows.size())),
                new SummaryItem("Boys", String.valueOf(boys)),
                new SummaryItem("Girls", String.valueOf(girls)),
                new SummaryItem("Class and section as in", session.getName())));

        for (Object[] r : rows) {
            sink.row(List.of(
                    dash(r[0]),
                    ReportCells.name((String) r[1], (String) r[2]),
                    dash(r[3]),
                    ReportCells.date((LocalDate) r[4]),
                    dash(r[5]),
                    dash(r[6]),
                    ReportCells.date((LocalDate) r[7]),
                    dash(r[8]),
                    dash(r[9])));
        }
    }
}
