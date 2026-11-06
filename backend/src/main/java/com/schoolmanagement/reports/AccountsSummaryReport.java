package com.schoolmanagement.reports;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.finance.ExpenseRepository;
import com.schoolmanagement.finance.Money;
import com.schoolmanagement.finance.PaymentRepository;
import com.schoolmanagement.reports.dto.ReportColumn;
import com.schoolmanagement.reports.dto.ReportDefinition;
import com.schoolmanagement.reports.dto.ReportParameterSpec;
import com.schoolmanagement.reports.dto.SummaryItem;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Money in and out, month by month: fees collected, expenses, and the
 * difference. Salary paid is already an expense, so it is in that column.
 * (The loan repayments column went with staff loans, 2026-11-07.)
 *
 * <p>The net is cash in minus cash out, as on the dashboard -- not profit.
 */
@Component
class AccountsSummaryReport implements Report {

    static final int MAX_MONTHS = 24;

    private static final List<ReportColumn> COLUMNS = List.of(
            ReportColumn.text("Month"),
            ReportColumn.money("Fees Collected"),
            ReportColumn.money("Expenses"),
            ReportColumn.money("Net"));

    private final PaymentRepository payments;
    private final ExpenseRepository expenses;

    AccountsSummaryReport(PaymentRepository payments, ExpenseRepository expenses) {
        this.payments = payments;
        this.expenses = expenses;
    }

    @Override
    public ReportDefinition definition() {
        return new ReportDefinition(
                "accounts-summary",
                "Accounts summary",
                "Money in and out month by month: fees, expenses and the net.",
                ReportDefinition.Category.FINANCIAL,
                "report:financial",
                List.of(
                        ReportParameterSpec.required("fromMonth", "From month", ReportParameterSpec.Kind.MONTH, null),
                        ReportParameterSpec.required("toMonth", "To month", ReportParameterSpec.Kind.MONTH,
                                "At most %d months.".formatted(MAX_MONTHS))));
    }

    @Override
    public List<ReportColumn> columns() {
        return COLUMNS;
    }

    @Override
    public void produce(ReportParameters parameters, RowSink sink) {
        YearMonth first = parameters.requiredMonth("fromMonth");
        YearMonth last = parameters.requiredMonth("toMonth");
        if (first.isAfter(last)) {
            throw new BusinessRuleException("fromMonth must not be after toMonth");
        }
        if (first.plusMonths(MAX_MONTHS - 1).isBefore(last)) {
            throw new BusinessRuleException("At most %d months at a time".formatted(MAX_MONTHS));
        }

        var from = first.atDay(1);
        var to = last.atEndOfMonth();
        Map<YearMonth, BigDecimal> fees = byMonth(payments.sumCollectedByMonth(from, to));
        Map<YearMonth, BigDecimal> spent = byMonth(expenses.sumByMonth(from, to));

        BigDecimal[] totals = {BigDecimal.ZERO, BigDecimal.ZERO};
        for (YearMonth m = first; !m.isAfter(last); m = m.plusMonths(1)) {
            totals[0] = totals[0].add(fees.getOrDefault(m, BigDecimal.ZERO));
            totals[1] = totals[1].add(spent.getOrDefault(m, BigDecimal.ZERO));
        }
        sink.summary(List.of(
                new SummaryItem("Fees collected", Money.format(totals[0])),
                new SummaryItem("Expenses", Money.format(totals[1])),
                new SummaryItem("Net", Money.format(totals[0].subtract(totals[1])))));

        for (YearMonth m = first; !m.isAfter(last); m = m.plusMonths(1)) {
            BigDecimal f = fees.getOrDefault(m, BigDecimal.ZERO);
            BigDecimal e = spent.getOrDefault(m, BigDecimal.ZERO);
            sink.row(List.of(m.toString(), Money.format(f), Money.format(e), Money.format(f.subtract(e))));
        }
    }

    private static Map<YearMonth, BigDecimal> byMonth(List<Object[]> rows) {
        Map<YearMonth, BigDecimal> totals = new HashMap<>();
        for (Object[] row : rows) {
            totals.put(YearMonth.of(((Number) row[0]).intValue(), ((Number) row[1]).intValue()),
                    (BigDecimal) row[2]);
        }
        return totals;
    }
}
