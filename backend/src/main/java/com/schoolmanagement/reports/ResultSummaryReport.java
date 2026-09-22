package com.schoolmanagement.reports;

import com.schoolmanagement.exams.ResultService;
import com.schoolmanagement.exams.dto.ClassResultResponse;
import com.schoolmanagement.exams.dto.StudentResultResponse;
import com.schoolmanagement.reports.dto.ReportColumn;
import com.schoolmanagement.reports.dto.ReportDefinition;
import com.schoolmanagement.reports.dto.ReportParameterSpec;
import com.schoolmanagement.reports.dto.SummaryItem;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * One section's results for one exam, ranked (DSH-7).
 *
 * <p>A thin re-presentation of {@code ResultService.classResults}. Ranking,
 * grading, the pass mark and the decision about what a missing paper means are
 * all settled there, and deriving any of them again here would produce a
 * report that could disagree with the marksheet it claims to summarise -- on
 * the document a parent is most likely to be shown.
 *
 * <p>That reuse also carries the publication rule for free: the service
 * refuses an unpublished exam to anyone without the staff permission, so this
 * report cannot become a way to read results before they are released.
 */
@Component
class ResultSummaryReport implements Report {

    private static final List<ReportColumn> COLUMNS = List.of(
            ReportColumn.number("Rank"),
            ReportColumn.text("Admission No"),
            ReportColumn.text("Student"),
            ReportColumn.number("Marks"),
            ReportColumn.number("Out Of"),
            ReportColumn.number("Percentage"),
            ReportColumn.text("Grade"),
            ReportColumn.number("Passed"),
            ReportColumn.number("Failed"),
            ReportColumn.number("Absent"),
            ReportColumn.text("Result"));

    private final ResultService results;

    ResultSummaryReport(ResultService results) {
        this.results = results;
    }

    @Override
    public ReportDefinition definition() {
        return new ReportDefinition(
                "result-summary",
                "Result summary",
                "Ranked results for one section in one exam, with grades and pass counts.",
                ReportDefinition.Category.ACADEMIC,
                "report:academic",
                List.of(
                        ReportParameterSpec.required(
                                "examId", "Exam", ReportParameterSpec.Kind.EXAM, null),
                        ReportParameterSpec.required(
                                "sectionId", "Section", ReportParameterSpec.Kind.SECTION,
                                "Results are ranked within the section.")));
    }

    @Override
    public List<ReportColumn> columns() {
        return COLUMNS;
    }

    @Override
    public void produce(ReportParameters parameters, RowSink sink) {
        UUID examId = parameters.requiredId("examId");
        UUID sectionId = parameters.requiredId("sectionId");

        ClassResultResponse classResults = results.classResults(examId, sectionId);

        sink.summary(List.of(
                new SummaryItem("Exam", classResults.examName()),
                new SummaryItem("Class", classResults.className()),
                new SummaryItem("Section", classResults.sectionName()),
                new SummaryItem("Students", String.valueOf(classResults.studentCount())),
                new SummaryItem("Passed", String.valueOf(classResults.passedCount())),
                new SummaryItem("Class average", classResults.classAverage()),
                new SummaryItem("Highest", classResults.highestPercentage()),
                // Stated on the report itself: a provisional sheet that looks
                // identical to a final one is how an unpublished mark gets
                // circulated as a result.
                new SummaryItem("Published", classResults.published() ? "Yes" : "No")));

        for (StudentResultResponse result : classResults.results()) {
            sink.row(toCells(result));
        }
    }

    private List<String> toCells(StudentResultResponse result) {
        List<String> cells = new ArrayList<>(COLUMNS.size());
        // Null until published, and null for a student with no countable
        // marks. Either way there is no rank to print.
        cells.add(result.sectionRank() == null ? "-" : String.valueOf(result.sectionRank()));
        cells.add(dash(result.admissionNumber()));
        cells.add(dash(result.studentName()));
        cells.add(dash(result.totalMarks()));
        cells.add(dash(result.totalMaxMarks()));
        cells.add(dash(result.percentage()));
        cells.add(dash(result.grade()));
        cells.add(String.valueOf(result.subjectsPassed()));
        cells.add(String.valueOf(result.subjectsFailed()));
        cells.add(String.valueOf(result.subjectsAbsent()));
        cells.add(result.passed() ? "PASS" : "FAIL");
        return cells;
    }

    private String dash(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }
}
