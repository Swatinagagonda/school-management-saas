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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.schoolmanagement.reports.ReportCells.dash;

/**
 * What the school chose not to charge: concessions on invoices issued in a
 * period, and late fees waived on them, with the reason given.
 *
 * <p>The waived amount is kept from V25 on. A waiver made earlier shows "Not
 * recorded" and is counted, not guessed, in the summary.
 */
@Component
class DiscountReport implements Report {

    static final String NOT_RECORDED = "Not recorded";

    private static final List<ReportColumn> COLUMNS = List.of(
            ReportColumn.text("Invoice No"),
            ReportColumn.text("Month"),
            ReportColumn.text("Student"),
            ReportColumn.text("Admission No"),
            ReportColumn.text("Class"),
            ReportColumn.money("Concession"),
            ReportColumn.money("Late Fee Waived"),
            ReportColumn.text("Waiver Reason"));

    private final InvoiceRepository invoices;

    DiscountReport(InvoiceRepository invoices) {
        this.invoices = invoices;
    }

    @Override
    public ReportDefinition definition() {
        return new ReportDefinition(
                "discounts",
                "Discounts",
                "Concessions and waived late fees on invoices issued over a period.",
                ReportDefinition.Category.FINANCIAL,
                "report:financial",
                List.of(
                        ReportParameterSpec.required("from", "Issued from", ReportParameterSpec.Kind.DATE, null),
                        ReportParameterSpec.required("to", "Issued to", ReportParameterSpec.Kind.DATE, null),
                        ReportParameterSpec.optional("classId", "Class", ReportParameterSpec.Kind.CLASS, null)));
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

        List<Invoice> rows = invoices.findDiscountedBetween(from, to).stream()
                .filter(i -> classId == null
                        || (i.getSchoolClass() != null && i.getSchoolClass().getUuid().equals(classId)))
                .toList();

        BigDecimal concessions = BigDecimal.ZERO;
        BigDecimal waived = BigDecimal.ZERO;
        int unrecorded = 0;
        for (Invoice i : rows) {
            concessions = concessions.add(i.getDiscountAmount());
            if (i.isFineWaived()) {
                if (i.getFineWaivedAmount() == null) {
                    unrecorded++;
                } else {
                    waived = waived.add(i.getFineWaivedAmount());
                }
            }
        }

        List<SummaryItem> summary = new ArrayList<>(List.of(
                new SummaryItem("Invoices", String.valueOf(rows.size())),
                new SummaryItem("Concessions", Money.format(concessions)),
                new SummaryItem("Late fees waived", Money.format(waived))));
        if (unrecorded > 0) {
            summary.add(new SummaryItem("Waivers with no amount recorded", String.valueOf(unrecorded)));
        }
        sink.summary(summary);

        for (Invoice i : rows) {
            String waivedCell = !i.isFineWaived() ? "-"
                    : i.getFineWaivedAmount() == null ? NOT_RECORDED : Money.format(i.getFineWaivedAmount());
            sink.row(List.of(
                    i.getInvoiceNumber(),
                    dash(i.getBillingPeriod()),
                    i.getStudent().fullName(),
                    i.getStudent().getAdmissionNumber(),
                    i.getSchoolClass() == null ? "-" : i.getSchoolClass().getName(),
                    Money.format(i.getDiscountAmount()),
                    waivedCell,
                    i.isFineWaived() ? dash(i.getFineWaiveReason()) : "-"));
        }
    }
}
