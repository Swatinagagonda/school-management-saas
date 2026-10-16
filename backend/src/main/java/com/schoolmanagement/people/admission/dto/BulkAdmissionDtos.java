package com.schoolmanagement.people.admission.dto;

import java.util.List;
import java.util.UUID;

/** Bulk admission from an Excel file (STEP 2B-b). */
public final class BulkAdmissionDtos {

    private BulkAdmissionDtos() {
    }

    /**
     * What the file would admit, and every reason it cannot yet. Nothing is
     * saved. {@code fileHash} identifies the file; the import must send the
     * same file and hash.
     */
    public record Preview(
            String fileHash,
            String sectionName,
            int studentCount,
            /** Problems with the file as a whole (seats, plan limit); each blocks the import. */
            List<String> fileProblems,
            /** Headers in the file that are not ours, and are ignored. */
            List<String> ignoredColumns,
            List<Row> rows,
            /** Each parent in the file once, by phone number, with anyone already on file who matches. */
            List<Parent> parents,
            int errorCount,
            int warningCount,
            boolean canImport
    ) {
    }

    public record Row(
            /** The row number in the spreadsheet, as Excel shows it. */
            int row,
            String studentName,
            String gender,
            String dateOfBirth,
            String rollNumber,
            String parent1,
            String parent2,
            List<Problem> errors,
            List<Problem> warnings
    ) {
    }

    /** {@code column} is the spreadsheet header, or null when it is about the whole row. */
    public record Problem(String column, String message) {
    }

    public record Parent(
            /** The last ten digits of the phone number: what the import's choices are keyed by. */
            String key,
            String name,
            String phone,
            List<Integer> rows,
            List<Match> matches
    ) {
    }

    /** A parent already on file with the same phone number. */
    public record Match(
            UUID guardianId,
            String name,
            String phone,
            List<String> children,
            /** Also the same name: the preview ticks "same parent" for these. */
            boolean sameName
    ) {
    }

    public record Result(UUID sectionId, String sectionName, int admitted, List<Admitted> students) {
    }

    public record Admitted(int row, UUID studentId, String name, String admissionNumber) {
    }
}
