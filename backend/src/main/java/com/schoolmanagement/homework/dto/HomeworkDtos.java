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
            Instant postedAt,
            /** When the poster sent it to families at once as urgent; null when it waits for the evening. */
            Instant sentNowAt) {
    }

    /** The teacher's dashboard card: this week's homework, and as class teacher, today's lessons. */
    public record TeacherSummary(int postedThisWeek, LocalDate weekStart, List<ClassToday> classToday) {
    }

    /** One section the reader is class teacher of: today's subjects on its timetable. */
    public record ClassToday(String sectionName, List<SubjectToday> subjects) {
    }

    /** {@code set}: homework was posted today for this subject and section. */
    public record SubjectToday(String subjectName, boolean set) {
    }

    /** The portal home card: what is due on the next school day, child by child. */
    public record DueNext(LocalDate dueOn, List<ChildDue> children) {
    }

    public record ChildDue(UUID childId, String childName, List<DueItem> items) {
    }

    /** A subject and the first line of its homework. */
    public record DueItem(String subjectName, String firstLine) {
    }

    /** The evening homework message and its time, on the Parent alerts settings page. */
    public record AlertSettings(boolean enabled, @NotNull com.schoolmanagement.messaging.AlertRoute route,
                                @NotNull java.time.LocalTime sendAt) {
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
