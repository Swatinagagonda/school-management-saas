package com.schoolmanagement.reports;

import com.schoolmanagement.attendance.staff.AttendanceSource;
import com.schoolmanagement.attendance.staff.StaffAttendance;
import com.schoolmanagement.attendance.staff.StaffAttendanceStatus;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.reports.dto.ReportColumn;
import com.schoolmanagement.reports.dto.ReportDefinition;
import com.schoolmanagement.reports.dto.ReportParameterSpec;
import com.schoolmanagement.reports.dto.SummaryItem;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Staff attendance for a range, one row per active staff member.
 *
 * <p>Only working days count: the school's week less holidays, and nothing
 * after today. A mark on a Sunday or a holiday is left out, as salary leaves
 * it out. The percentage is over the days marked, with leave set aside --
 * approved leave neither rewards nor punishes -- and a half day counting
 * half. Average entry time is over the days a card was scanned.
 */
@Component
class StaffAttendanceSummaryReport implements Report {

    private static final List<ReportColumn> COLUMNS = List.of(
            ReportColumn.text("Employee No"),
            ReportColumn.text("Name"),
            ReportColumn.text("Designation"),
            ReportColumn.number("Working Days"),
            ReportColumn.number("Present"),
            ReportColumn.number("Late"),
            ReportColumn.number("Half Day"),
            ReportColumn.number("Absent"),
            ReportColumn.number("Leave"),
            ReportColumn.number("Not Marked"),
            ReportColumn.number("Attendance %"),
            ReportColumn.text("Average Entry"),
            ReportColumn.number("Scanned"));

    private final StaffWorkingDays days;

    StaffAttendanceSummaryReport(StaffWorkingDays days) {
        this.days = days;
    }

    @Override
    public ReportDefinition definition() {
        return new ReportDefinition(
                "staff-attendance-summary",
                "Staff attendance summary",
                "Days present, late, absent and on leave per staff member, with average entry time.",
                ReportDefinition.Category.STAFF,
                "staff_attendance:read",
                List.of(
                        ReportParameterSpec.required("from", "From", ReportParameterSpec.Kind.DATE, null),
                        ReportParameterSpec.required("to", "To", ReportParameterSpec.Kind.DATE,
                                "At most %d days.".formatted(StaffWorkingDays.MAX_DAYS))));
    }

    @Override
    public List<ReportColumn> columns() {
        return COLUMNS;
    }

    @Override
    public void produce(ReportParameters parameters, RowSink sink) {
        StaffWorkingDays.Month month = days.load(parameters);
        sink.summary(List.of(
                new SummaryItem("From", month.from().toString()),
                new SummaryItem("To", month.to().toString()),
                new SummaryItem("Staff", String.valueOf(month.staff().size()))));

        for (Staff staff : month.staff()) {
            sink.row(cells(staff, month));
        }
    }

    private List<String> cells(Staff staff, StaffWorkingDays.Month month) {
        int working = 0;
        int unmarked = 0;
        int scanned = 0;
        long entrySeconds = 0;
        Map<StaffAttendanceStatus, Integer> counts = new EnumMap<>(StaffAttendanceStatus.class);

        for (LocalDate day = month.from(); !day.isAfter(month.to()); day = day.plusDays(1)) {
            if (!month.isWorkingDay(staff, day)) {
                continue;
            }
            working++;
            StaffAttendance mark = month.on(staff, day);
            if (mark == null) {
                unmarked++;
                continue;
            }
            counts.merge(mark.getStatus(), 1, Integer::sum);
            LocalTime entry = days.entryTime(mark);
            if (mark.getSource() == AttendanceSource.QR && entry != null) {
                scanned++;
                entrySeconds += entry.toSecondOfDay();
            }
        }

        int present = counts.getOrDefault(StaffAttendanceStatus.PRESENT, 0);
        int late = counts.getOrDefault(StaffAttendanceStatus.LATE, 0);
        int half = counts.getOrDefault(StaffAttendanceStatus.HALF_DAY, 0);
        int absent = counts.getOrDefault(StaffAttendanceStatus.ABSENT, 0);

        List<String> cells = new ArrayList<>(COLUMNS.size());
        cells.add(staff.getEmployeeNumber());
        cells.add(staff.fullName());
        cells.add(dash(staff.getDesignation()));
        cells.add(String.valueOf(working));
        cells.add(String.valueOf(present));
        cells.add(String.valueOf(late));
        cells.add(String.valueOf(half));
        cells.add(String.valueOf(absent));
        cells.add(String.valueOf(counts.getOrDefault(StaffAttendanceStatus.LEAVE, 0)));
        cells.add(String.valueOf(unmarked));
        cells.add(percentage(present + late, half, present + late + half + absent));
        cells.add(scanned == 0 ? "-" : LocalTime.ofSecondOfDay(entrySeconds / scanned).toString().substring(0, 5));
        cells.add(String.valueOf(scanned));
        return cells;
    }

    /** A dash, not zero, when nothing was marked: a missing register is not a person who never came. */
    private static String percentage(int full, int half, int counted) {
        if (counted == 0) {
            return "-";
        }
        return BigDecimal.valueOf(full * 2L + half)
                .multiply(BigDecimal.valueOf(50))
                .divide(BigDecimal.valueOf(counted), 2, RoundingMode.HALF_UP)
                .toPlainString();
    }

    private static String dash(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }
}
