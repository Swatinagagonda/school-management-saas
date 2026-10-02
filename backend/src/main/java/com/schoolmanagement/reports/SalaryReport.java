package com.schoolmanagement.reports;

import com.schoolmanagement.finance.Money;
import com.schoolmanagement.payroll.SalarySlip;
import com.schoolmanagement.payroll.SalarySlipRepository;
import com.schoolmanagement.payroll.SalarySlipStatus;
import com.schoolmanagement.reports.dto.ReportColumn;
import com.schoolmanagement.reports.dto.ReportDefinition;
import com.schoolmanagement.reports.dto.ReportParameterSpec;
import com.schoolmanagement.reports.dto.SummaryItem;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

import static com.schoolmanagement.reports.ReportCells.dash;

/**
 * A month's salary slips, one row each: what the Staff salary page shows,
 * as a report to export. Cancelled slips are listed, so the month's history
 * is complete, but never added into the totals.
 */
@Component
class SalaryReport implements Report {

    private static final List<ReportColumn> COLUMNS = List.of(
            ReportColumn.text("Slip No"),
            ReportColumn.text("Employee No"),
            ReportColumn.text("Name"),
            ReportColumn.text("Designation"),
            ReportColumn.number("Present"),
            ReportColumn.number("Absent"),
            ReportColumn.number("Late"),
            ReportColumn.number("Half Day"),
            ReportColumn.number("Leave"),
            ReportColumn.money("Basic"),
            ReportColumn.money("Attendance Cut"),
            ReportColumn.money("Bonuses"),
            ReportColumn.money("Deductions"),
            ReportColumn.money("Net Pay"),
            ReportColumn.text("Status"),
            ReportColumn.text("Paid On"));

    private final SalarySlipRepository slips;

    SalaryReport(SalarySlipRepository slips) {
        this.slips = slips;
    }

    @Override
    public ReportDefinition definition() {
        return new ReportDefinition(
                "salary",
                "Salary",
                "A month's salary slips: attendance, pay, bonuses and deductions, and whether paid.",
                ReportDefinition.Category.STAFF,
                "payroll:read",
                List.of(ReportParameterSpec.required("month", "Month", ReportParameterSpec.Kind.MONTH, null)));
    }

    @Override
    public List<ReportColumn> columns() {
        return COLUMNS;
    }

    @Override
    public void produce(ReportParameters parameters, RowSink sink) {
        YearMonth month = parameters.requiredMonth("month");
        List<SalarySlip> rows = slips.findForPeriod(month.toString()).stream().distinct().toList();

        BigDecimal net = BigDecimal.ZERO;
        BigDecimal paid = BigDecimal.ZERO;
        int counted = 0;
        for (SalarySlip s : rows) {
            if (s.getStatus() == SalarySlipStatus.CANCELLED) {
                continue;
            }
            counted++;
            net = net.add(s.getNetPay());
            if (s.getStatus() == SalarySlipStatus.PAID) {
                paid = paid.add(s.getNetPay());
            }
        }
        sink.summary(List.of(
                new SummaryItem("Slips", String.valueOf(counted)),
                new SummaryItem("Net pay", Money.format(net)),
                new SummaryItem("Paid", Money.format(paid)),
                new SummaryItem("Still to pay", Money.format(net.subtract(paid)))));

        for (SalarySlip s : rows) {
            sink.row(List.of(
                    s.getSlipNumber(),
                    dash(s.getStaff().getEmployeeNumber()),
                    s.getStaff().fullName(),
                    dash(s.getStaff().getDesignation()),
                    String.valueOf(s.getPresentDays()),
                    String.valueOf(s.getAbsentDays()),
                    String.valueOf(s.getLateDays()),
                    String.valueOf(s.getHalfDays()),
                    String.valueOf(s.getLeaveDays()),
                    Money.format(s.getBasicSalary()),
                    Money.format(s.getAttendanceCut()),
                    Money.format(s.getBonusTotal()),
                    Money.format(s.getDeductionTotal()),
                    Money.format(s.getNetPay()),
                    label(s.getStatus()),
                    ReportCells.date(s.getPaidOn())));
        }
    }

    private static String label(SalarySlipStatus status) {
        return status.name().charAt(0) + status.name().substring(1).toLowerCase();
    }
}
