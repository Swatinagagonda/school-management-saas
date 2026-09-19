package com.schoolmanagement.platform.session.dto;

import com.schoolmanagement.platform.session.AcademicSession;

import java.time.LocalDate;
import java.util.UUID;

public record AcademicSessionResponse(
        UUID id,
        String name,
        LocalDate startDate,
        LocalDate endDate,
        boolean current
) {
    public static AcademicSessionResponse from(AcademicSession session) {
        return new AcademicSessionResponse(session.getUuid(), session.getName(),
                session.getStartDate(), session.getEndDate(), session.isCurrent());
    }
}
