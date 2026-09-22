package com.schoolmanagement.reports;

import com.schoolmanagement.finance.FinanceReportService;
import com.schoolmanagement.finance.Money;
import com.schoolmanagement.finance.PaymentRepository;
import com.schoolmanagement.finance.dto.CollectionSummary;
import com.schoolmanagement.reports.dto.ReportColumn;
import com.schoolmanagement.reports.dto.ReportDefinition;
import com.schoolmanagement.reports.dto.ReportParameterSpec;
import com.schoolmanagement.reports.dto.SummaryItem;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * What came in over a period: the receipt register, under the totals (DSH-7).
 *
 * <p>The totals are not recomputed here. {@code FinanceReportService} already
 * answers "what was billed, collected, outstanding and spent" for
 * {@code /finance/summary}, and a second implementation would be a second
 * opinion -- two screens quoting different collection figures for the same
 * month is worse than having only one of them.
 *
 * <p>What this adds is the register beneath: the individual receipts that make
 * up the total, which is what someone reconciling a bank deposit actually
 * needs. That part streams, because a year of receipts is the largest result
 * set this system produces.
 */
@Component
class FeeCollectionReport implements Report {

    private static final List<ReportColumn> COLUMNS = List.of(
            ReportColumn.text("Receipt No"),
            ReportColumn.text("Date"),
            ReportColumn.text("Admission No"),
            ReportColumn.text("Student"),
            ReportColumn.text("Method"),
            ReportColumn.text("Reference"),
            ReportColumn.text("Status"),
            ReportColumn.number("Amount"));

    private final PaymentRepository payments;
    private final FinanceReportService financeReports;

    FeeCollectionReport(PaymentRepository payments, FinanceReportService financeReports) {
        this.payments = payments;
        this.financeReports = financeReports;
    }

    @Override
    public ReportDefinition definition() {
        return new ReportDefinition(
                "fee-collection",
                "Fee collection",
                "Every receipt over a period, with billed, collected and outstanding totals.",
                ReportDefinition.Category.FINANCIAL,
                "report:financial",
                List.of(
                        ReportParameterSpec.required(
                                "from", "From", ReportParameterSpec.Kind.DATE, null),
                        ReportParameterSpec.required(
                                "to", "To", ReportParameterSpec.Kind.DATE, null)));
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

        CollectionSummary summary = financeReports.collections(from, to);

        sink.summary(List.of(
                new SummaryItem("Billed", summary.billed()),
                new SummaryItem("Collected", summary.collected()),
                new SummaryItem("Outstanding", summary.outstanding()),
                new SummaryItem("Spent", summary.expenses()),
                new SummaryItem("Net position", summary.netPosition())));

        try (Stream<Object[]> rows = payments.streamCollectionRegister(from, to)) {
            rows.forEach(row -> sink.row(toCells(row)));
        }
    }

    private List<String> toCells(Object[] row) {
        LocalDate date = (LocalDate) row[1];
        String firstName = (String) row[3];
        String lastName = (String) row[4];

        List<String> cells = new ArrayList<>(COLUMNS.size());
        cells.add(text(row[0]));
        cells.add(date == null ? "-" : date.toString());
        cells.add(text(row[2]));
        cells.add(lastName == null || lastName.isBlank()
                ? String.valueOf(firstName) : firstName + " " + lastName);
        cells.add(text(row[5]));
        cells.add(dash(row[8]));
        cells.add(text(row[7]));
        cells.add(Money.format((BigDecimal) row[6]));
        return cells;
    }

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private String dash(Object value) {
        String text = text(value);
        return text.isBlank() ? "-" : text;
    }
}
