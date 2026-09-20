package com.schoolmanagement.attendance.dto;

import com.schoolmanagement.attendance.HolidayType;

import java.time.LocalDate;
import java.util.UUID;

public record HolidayResponse(
        UUID id,
        LocalDate date,
        String name,
        HolidayType holidayType,
        UUID campusId,
        String campusName,
        boolean wholeSchool
) {
}
