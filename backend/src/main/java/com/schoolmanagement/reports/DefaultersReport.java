package com.schoolmanagement.reports;

import com.schoolmanagement.finance.FinanceReportService;
import com.schoolmanagement.finance.dto.DefaulterReport;
import com.schoolmanagement.finance.dto.DefaulterRow;
import com.schoolmanagement.reports.dto.ReportColumn;
import com.schoolmanagement.reports.dto.ReportDefinition;
import com.schoolmanagement.reports.dto.ReportParameterSpec;
import com.schoolmanagement.reports.dto.SummaryItem;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

/**
 * Who owes money, and how late it is (FEE-14, DSH-7).
 *
 * <p>Entirely a re-presentation of {@code FinanceReportService.defaulters}.
 * The ageing buckets, the per-family grouping and the single query for
 * guardian phone numbers are all decided there; this class turns that answer
 * into the hub's table shape so it can be exported like any other report.
 *
 * <p>It does not stream. The result is one row per family in arrears, which is
 * a fraction of the school and is already materialised by the service it calls
 * -- pretending otherwise would mean reimplementing that query here purely to
 * be able to say the word.
 */
@Component
class DefaultersReport implements Report {

    private static final List<ReportColumn> COLUMNS = List.of(
            ReportColumn.text("Admission No"),
            ReportColumn.text("Student"),
            ReportColumn.text("Class"),
            ReportColumn.text("Guardian Phone"),
            ReportColumn.number("Invoices"),
            ReportColumn.number("Total Due"),
            ReportColumn.number("0-30 Days"),
            ReportColumn.number("31-60 Days"),
            ReportColumn.number("61-90 Days"),
            ReportColumn.number("Over 90 Days"),
            ReportColumn.number("Oldest (Days)"));

    private final FinanceReportService financeReports;

    DefaultersReport(FinanceReportService financeReports) {
        this.financeReports = financeReports;
    }

    @Override
    public ReportDefinition definition() {
        return new ReportDefinition(
                "defaulters",
                "Fee defaulters",
                "Families with overdue fees, aged into 30-day buckets.",
                ReportDefinition.Category.FINANCIAL,
                "report:financial",
                List.of(ReportParameterSpec.optional(
                        "asOf", "As of", ReportParameterSpec.Kind.DATE,
                        "Defaults to today. Set it to age the debt as at an earlier date.")));
    }

    @Override
    public List<ReportColumn> columns() {
        return COLUMNS;
    }

    @Override
    public void produce(ReportParameters parameters, RowSink sink) {
        LocalDate asOf = parameters.dateOrToday("asOf");
        DefaulterReport report = financeReports.defaulters(asOf);

        sink.summary(List.of(
                new SummaryItem("As of", report.asOf().toString()),
                new SummaryItem("Families in arrears", String.valueOf(report.studentCount())),
                new SummaryItem("Total outstanding", report.totalOutstanding())));

        for (DefaulterRow row : report.rows()) {
            sink.row(List.of(
                    dash(row.admissionNumber()),
                    dash(row.studentName()),
                    dash(row.className()),
                    // A defaulters list exists to be phoned down. A missing
                    // number is a gap in the data someone must fill, so it is
                    // marked rather than left blank.
                    dash(row.guardianPhone()),
                    String.valueOf(row.overdueInvoices()),
                    row.totalOutstanding(),
                    row.current0To30(),
                    row.days31To60(),
                    row.days61To90(),
                    row.over90Days(),
                    String.valueOf(row.oldestDebtDays())));
        }
    }

    private String dash(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }
}
