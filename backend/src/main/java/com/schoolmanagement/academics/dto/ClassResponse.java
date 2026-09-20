package com.schoolmanagement.academics.dto;

import java.util.List;
import java.util.UUID;

/** A class with its sections, as the academics screen renders it. */
public record ClassResponse(
        UUID id,
        String name,
        int numericLevel,
        int displayOrder,
        UUID campusId,
        String campusName,
        List<SectionResponse> sections,
        long totalStudents
) {
}
