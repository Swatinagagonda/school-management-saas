package com.schoolmanagement.academics.dto;

import com.schoolmanagement.academics.subject.SubjectType;

import java.util.UUID;

public record SubjectResponse(
        UUID id,
        String name,
        String code,
        SubjectType subjectType,
        /** How many classes currently study it; guards deletion. */
        long classCount
) {
}
