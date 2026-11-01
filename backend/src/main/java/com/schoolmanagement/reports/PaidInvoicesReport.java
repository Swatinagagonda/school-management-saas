package com.schoolmanagement.reports;

import com.schoolmanagement.finance.Invoice;
import com.schoolmanagement.finance.InvoiceRepository;
import com.schoolmanagement.finance.Money;
import com.schoolmanagement.reports.dto.ReportColumn;
import com.schoolmanagement.reports.dto.ReportDefinition;
import com.schoolmanagement.reports.dto.ReportParameterSpec;
import com.schoolmanagement.reports.dto.SummaryItem;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.schoolmanagement.reports.ReportCells.dash;

/**
 * Invoices paid in full over a period, with the day each was settled: the
 * reference's "list of paid invoices". The day is that of the last payment
 * towards it that still stands.
 */
@Component
class PaidInvoicesReport implements Report {

    private static final List<ReportColumn> COLUMNS = List.of(
            ReportColumn.text("Bill no."),
            ReportColumn.text("Month"),
            ReportColumn.text("Student"),
            ReportColumn.text("Admission No"),
            ReportColumn.text("Class"),
            ReportColumn.money("Amount"),
            ReportColumn.text("Paid On"));

    private final InvoiceRepository invoices;

    PaidInvoicesReport(InvoiceRepository invoices) {
        this.invoices = invoices;
    }

    @Override
    public ReportDefinition definition() {
        return new ReportDefinition(
                "paid-invoices",
                "Paid fee bills",
                "Fee bills paid in full over a period, and the day each was settled.",
                ReportDefinition.Category.FINANCIAL,
                "report:financial",
                List.of(
                        ReportParameterSpec.required("from", "Paid from", ReportParameterSpec.Kind.DATE, null),
                        ReportParameterSpec.required("to", "Paid to", ReportParameterSpec.Kind.DATE, null),
                        ReportParameterSpec.optional("classId", "Class", ReportParameterSpec.Kind.CLASS,
                                "The class the fee bill was raised for.")));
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

        Map<Long, LocalDate> paidOn = new HashMap<>();
        for (Object[] row : invoices.findPaidBetween(from, to)) {
            paidOn.put((Long) row[0], (LocalDate) row[1]);
        }
        List<Invoice> rows = paidOn.isEmpty() ? List.of() : invoices.findAllByIdIn(paidOn.keySet()).stream()
                .filter(i -> classId == null
                        || (i.getSchoolClass() != null && i.getSchoolClass().getUuid().equals(classId)))
                .sorted(Comparator.comparing((Invoice i) -> paidOn.get(i.getId()))
                        .thenComparing(Invoice::getInvoiceNumber))
                .toList();

        BigDecimal total = rows.stream().map(Invoice::getNetAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        sink.summary(List.of(
                new SummaryItem("Fee bills", String.valueOf(rows.size())),
                new SummaryItem("Total", Money.format(total))));

        for (Invoice i : rows) {
            sink.row(List.of(
                    i.getInvoiceNumber(),
                    dash(i.getBillingPeriod()),
                    i.getStudent().fullName(),
                    i.getStudent().getAdmissionNumber(),
                    i.getSchoolClass() == null ? "-" : i.getSchoolClass().getName(),
                    Money.format(i.getNetAmount()),
                    paidOn.get(i.getId()).toString()));
        }
    }
}
