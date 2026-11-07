package com.schoolmanagement.exams.print;

import com.schoolmanagement.exams.ResultOutcome;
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
                            String attended, int workingDays, int recordedDays, LocalDate countedFrom,
                            String classTeacherRemark) {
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

    // ------------------------------------------------ combined result card

    /** An exam on a combined result card, in date order. */
    public record CombinedExam(UUID examId, String name, String weightage) {
    }

    /**
     * One exam's paper in a subject, as the card lists it.
     *
     * @param set           false when that exam had no paper in this subject
     *                      for the class: the subject is combined over the
     *                      exams that had it
     * @param marksObtained null when absent or not entered
     */
    public record CombinedMark(UUID examId, boolean set, String marksObtained, String maxMarks, boolean absent) {
    }

    /**
     * One subject across the chosen exams. Each exam's mark is scaled by its
     * weightage, and the sum divided by the weightage of the exams that had a
     * mark in it, so the combined mark is always out of 100.
     *
     * @param obtained the combined mark out of 100; null when a paper is
     *                 Absent (the result is Incomplete) or nothing is entered
     * @param minimum  the combined pass mark, worked the same way
     * @param passed   whether {@code obtained} reaches {@code minimum}; null
     *                 without a combined mark
     * @param grade    and {@code remark}: from the school's grade bands
     */
    public record CombinedSubject(UUID subjectId, String name, List<CombinedMark> marks, String obtained,
                                  String total, String minimum, Boolean passed, boolean absent,
                                  String grade, String remark) {
    }

    /**
     * One student's card.
     *
     * @param totalObtained the subjects' combined marks added up
     * @param totalMarks    100 for each subject with a combined mark
     * @param outcome       the shared rule: any Absent paper makes it Incomplete
     * @param position      in the section by combined percentage, ties shared;
     *                      null when the school does not print positions or
     *                      the result is not ranked
     */
    public record CombinedCard(UUID studentId, String name, String admissionNumber, String rollNumber,
                               String photoUrl, List<CombinedSubject> subjects, String totalObtained,
                               String totalMarks, String percentage, String grade, String remark,
                               ResultOutcome outcome, Integer position, int sectionSize,
                               String attended, int workingDays, int recordedDays, LocalDate countedFrom) {
    }

    /** A subject some of the chosen exams did not set: it is combined over those that did. */
    public record NotSetNote(String subjectName, List<String> examNames) {
    }

    /**
     * The combined result for a section, or one student in it.
     *
     * @param weightageTotal  the chosen exams' weightages added up
     * @param weightedAverage true when that is not 100: each subject is then
     *                        a weighted average of the exams, and the card says so
     * @param leftOut         chosen exams with no papers at all for the class
     */
    public record CombinedResult(Letterhead school, String sessionName, String className, String sectionName,
                                 List<CombinedExam> exams, String weightageTotal, boolean weightedAverage,
                                 List<NotSetNote> notSet, List<String> leftOut, boolean showPosition,
                                 LocalDate attendanceFrom, LocalDate attendanceTo, List<CombinedCard> cards) {
    }
}
