package com.schoolmanagement.reports;

import com.schoolmanagement.attendance.staff.AttendanceSource;
import com.schoolmanagement.attendance.staff.StaffAttendance;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.reports.dto.ReportColumn;
import com.schoolmanagement.reports.dto.ReportDefinition;
import com.schoolmanagement.reports.dto.ReportParameterSpec;
import com.schoolmanagement.reports.dto.SummaryItem;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;

/**
 * Staff attendance day by day, with the time each person came in: one row
 * per active staff member per working day, "Not marked" where the register
 * has nothing.
 */
@Component
class StaffAttendanceDailyReport implements Report {

    private static final List<ReportColumn> COLUMNS = List.of(
            ReportColumn.text("Date"),
            ReportColumn.text("Day"),
            ReportColumn.text("Employee No"),
            ReportColumn.text("Name"),
            ReportColumn.text("Status"),
            ReportColumn.text("Entry Time"),
            ReportColumn.text("Marked By"),
            ReportColumn.text("Scanned From"));

    private final StaffWorkingDays days;

    StaffAttendanceDailyReport(StaffWorkingDays days) {
        this.days = days;
    }

    @Override
    public ReportDefinition definition() {
        return new ReportDefinition(
                "staff-attendance-daily",
                "Staff attendance, day by day",
                "Each staff member's status and entry time for every working day.",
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

        for (LocalDate day = month.from(); !day.isAfter(month.to()); day = day.plusDays(1)) {
            for (Staff staff : month.staff()) {
                if (month.isWorkingDay(staff, day)) {
                    sink.row(cells(day, staff, month.on(staff, day)));
                }
            }
        }
    }

    private List<String> cells(LocalDate day, Staff staff, StaffAttendance mark) {
        LocalTime entry = mark == null ? null : days.entryTime(mark);
        return List.of(
                day.toString(),
                day.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                staff.getEmployeeNumber(),
                staff.fullName(),
                mark == null ? "Not marked" : label(mark),
                entry == null ? "-" : entry.toString().substring(0, 5),
                mark == null ? "-" : mark.getSource() == AttendanceSource.QR ? "Scan" : "By hand",
                scannedFrom(mark));
    }

    /** "103.21.4.7 · 40 m from school", or a dash for a day marked by hand. */
    static String scannedFrom(StaffAttendance mark) {
        if (mark == null || mark.getSource() != AttendanceSource.QR
                || (mark.getScanAddress() == null && mark.getScanDistanceMeters() == null)) {
            return "-";
        }
        String where = mark.getScanAddress() == null ? "" : mark.getScanAddress();
        if (mark.getScanDistanceMeters() != null) {
            where += (where.isEmpty() ? "" : " · ") + mark.getScanDistanceMeters() + " m from school";
        }
        return where;
    }

    private static String label(StaffAttendance mark) {
        return switch (mark.getStatus()) {
            case PRESENT -> "Present";
            case LATE -> "Late";
            case HALF_DAY -> "Half day";
            case ABSENT -> "Absent";
            case LEAVE -> "Leave";
        };
    }
}
