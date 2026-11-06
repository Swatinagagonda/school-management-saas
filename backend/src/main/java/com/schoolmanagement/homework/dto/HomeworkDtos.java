package com.schoolmanagement.homework.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Homework's requests and answers (owner, 2026-11-06). */
public final class HomeworkDtos {

    private HomeworkDtos() {
    }

    /** One homework, for one subject, to one or more sections of a class. */
    public record HomeworkRequest(
            @NotEmpty(message = "Tick at least one section") List<UUID> sectionIds,
            @NotNull(message = "Choose the subject") UUID subjectId,
            @NotBlank(message = "Write the homework") @Size(max = 4000, message = "Keep it under 4000 characters") String body,
            @NotNull(message = "Choose the day it is due") LocalDate dueOn) {
    }

    /** The same homework again, for a new day. */
    public record RepeatRequest(@NotNull(message = "Choose the day it is due") LocalDate dueOn) {
    }

    /** One of the teacher's own (section, subject) pairs this year: what the Post form offers. */
    public record PostOption(UUID classId, String className, UUID sectionId, String sectionName,
                             UUID subjectId, String subjectName) {
    }

    public record SectionRef(UUID id, String name) {
    }

    public record FileRef(UUID id, String fileName, String contentType, int sizeBytes) {
    }

    public record HomeworkResponse(
            UUID id,
            UUID classId,
            String className,
            UUID subjectId,
            String subjectName,
            List<SectionRef> sections,
            String body,
            LocalDate dueOn,
            String postedBy,
            /** The reader posted it: they may edit it, add or remove files, post it again and delete it. */
            boolean mine,
            List<FileRef> files,
            Instant postedAt) {
    }

    /** What a teacher's Homework page holds: their own, and their class's as class teacher. */
    public record HomeworkLists(
            List<HomeworkResponse> mine,
            /** Sections they are class teacher of, by name; empty when none. */
            List<String> myClassSections,
            List<HomeworkResponse> myClass) {
    }

    /** A file's bytes and how to send them. */
    public record FileContent(String fileName, String contentType, byte[] bytes) {
    }
}
