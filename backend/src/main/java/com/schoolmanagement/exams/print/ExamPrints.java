package com.schoolmanagement.exams.print;

import com.schoolmanagement.exams.dto.StudentResultResponse;
import com.schoolmanagement.finance.dto.Letterhead;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What the exam printouts are made from (STEP 2F-a): the server assembles the
 * facts, the browser lays out the paper -- as for receipts and salary slips.
 * Nothing here is stored; every figure comes from the exam's papers, marks and
 * the attendance register on the day it is printed.
 */
public final class ExamPrints {

    private ExamPrints() {
    }

    /** One paper as a timetable or admit card lists it. */
    public record Paper(LocalDate date, String day, LocalTime startTime, LocalTime endTime,
                        String subjectName, String room, String maxMarks) {
    }

    public record ClassPapers(String className, List<Paper> papers) {
    }

    /** The date sheet: every class's papers, in class order. */
    public record Timetable(Letterhead school, String examName, String sessionName,
                            LocalDate startDate, LocalDate endDate, List<ClassPapers> classes) {
    }

    /** @param photoUrl the student's photo path, as the student list gives it; null for none */
    public record AdmitCard(UUID studentId, String name, String admissionNumber, String rollNumber,
                            String className, String sectionName, String photoUrl) {
    }

    /** Admit cards for a class or one section; every card lists the class's papers. */
    public record AdmitCards(Letterhead school, String examName, String sessionName, String className,
                             List<Paper> papers, List<AdmitCard> cards) {
    }

    /**
     * One student's marksheet.
     *
     * @param result      the published result; its ranks are null when the
     *                    school does not print positions on marksheets
     * @param attended    present and late days, a half day counting half
     *                    ("112.5"), from the session's start to the exam's end
     * @param workingDays the school's working days in that span, holidays out
     * @param recordedDays days with any mark in the register in that span:
     *                    0 means attendance was not recorded, and fewer than
     *                    {@code workingDays} that only some days were
     * @param countedFrom where this student's attendance is counted from: the
     *                    session's start, or the day they were admitted if later
     */
    public record Marksheet(StudentResultResponse result, String rollNumber, String photoUrl,
                            String attended, int workingDays, int recordedDays, LocalDate countedFrom) {
    }

    /**
     * @param highest       subject id to the section's highest mark in it
     * @param showPosition  the school's setting; when false no rank is sent
     */
    public record Marksheets(Letterhead school, String examName, String sessionName,
                             String className, String sectionName, boolean showPosition,
                             LocalDate attendanceFrom, LocalDate attendanceTo,
                             Map<UUID, String> highest, List<Marksheet> sheets) {
    }

    public record SubjectColumn(UUID subjectId, String name, String maxMarks) {
    }

    /** A place in the top three; tied students share it. */
    public record PositionHolder(int position, String name, String admissionNumber, String percentage) {
    }

    /** The whole section on one sheet, with the top three. */
    public record Tabulation(Letterhead school, String examName, String sessionName, String className,
                             String sectionName, List<SubjectColumn> subjects,
                             List<StudentResultResponse> rows, Map<UUID, String> rollNumbers,
                             int passed, String classAverage, List<PositionHolder> positionHolders) {
    }

    public record Settings(boolean showPositionOnMarksheet) {
    }
}
