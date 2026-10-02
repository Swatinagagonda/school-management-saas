package com.schoolmanagement.reports;

import com.schoolmanagement.finance.Expense;
import com.schoolmanagement.finance.ExpenseRepository;
import com.schoolmanagement.finance.Money;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.reports.dto.ReportColumn;
import com.schoolmanagement.reports.dto.ReportDefinition;
import com.schoolmanagement.reports.dto.ReportParameterSpec;
import com.schoolmanagement.reports.dto.SummaryItem;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static com.schoolmanagement.reports.ReportCells.dash;

/**
 * Every expense over a period, optionally one category: the reference's
 * "expense report". The finance overview shows the latest few; this is the
 * whole register, with who recorded each.
 */
@Component
class ExpenseReport implements Report {

    private static final List<ReportColumn> COLUMNS = List.of(
            ReportColumn.text("Date"),
            ReportColumn.text("Category"),
            ReportColumn.text("Description"),
            ReportColumn.text("Vendor"),
            ReportColumn.text("Reference"),
            ReportColumn.text("Method"),
            ReportColumn.text("Campus"),
            ReportColumn.text("Recorded By"),
            ReportColumn.money("Amount"));

    private final ExpenseRepository expenses;
    private final UserRepository users;

    ExpenseReport(ExpenseRepository expenses, UserRepository users) {
        this.expenses = expenses;
        this.users = users;
    }

    @Override
    public ReportDefinition definition() {
        return new ReportDefinition(
                "expenses",
                "Expenses",
                "Every expense over a period, with who recorded it.",
                ReportDefinition.Category.FINANCIAL,
                "report:financial",
                List.of(
                        ReportParameterSpec.required("from", "From", ReportParameterSpec.Kind.DATE, null),
                        ReportParameterSpec.required("to", "To", ReportParameterSpec.Kind.DATE, null),
                        ReportParameterSpec.optional("category", "Category", ReportParameterSpec.Kind.TEXT,
                                "Leave blank for every category.")));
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
        String category = parameters.optionalText("category");

        List<Expense> rows = expenses.findForReport(from, to).stream()
                .filter(e -> category == null || e.getCategory().equalsIgnoreCase(category))
                .toList();
        Map<Long, String> recordedBy = ReportCells.userNames(users,
                rows.stream().map(Expense::getRecordedBy).toList());

        BigDecimal total = rows.stream().map(Expense::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        sink.summary(List.of(
                new SummaryItem("Expenses", String.valueOf(rows.size())),
                new SummaryItem("Total", Money.format(total))));

        for (Expense e : rows) {
            sink.row(List.of(
                    e.getExpenseDate().toString(),
                    e.getCategory(),
                    dash(e.getDescription()),
                    dash(e.getVendor()),
                    dash(e.getReferenceNumber()),
                    e.getPaymentMethod().name(),
                    e.getCampus() == null ? "-" : e.getCampus().getName(),
                    dash(recordedBy.get(e.getRecordedBy())),
                    Money.format(e.getAmount())));
        }
    }
}
