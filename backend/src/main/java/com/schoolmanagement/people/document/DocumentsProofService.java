package com.schoolmanagement.people.document;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.people.admission.AdmissionFormService;
import com.schoolmanagement.people.admission.dto.AdmissionFormPrint;
import com.schoolmanagement.people.document.dto.DocumentDtos.StudentDocumentResponse;
import com.schoolmanagement.platform.school.PrintLetterheadService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The "Documents received" proof for a student (owner, 2026-11-06): offered once at least one document is
 * received; documents still missing are listed as "Not received yet". The same letterhead and watermark as
 * every printout; never a document's number (none is kept).
 */
@Service
public class DocumentsProofService {

    /** The PDF and the name to save it under. */
    public record ProofFile(String fileName, byte[] pdf) {
    }

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    private final DocumentService documents;
    private final AdmissionFormService forms;
    private final PrintLetterheadService letterheads;

    public DocumentsProofService(DocumentService documents, AdmissionFormService forms, PrintLetterheadService letterheads) {
        this.documents = documents;
        this.forms = forms;
        this.letterheads = letterheads;
    }

    @Transactional(readOnly = true)
    public ProofFile proof(UUID studentId) {
        List<StudentDocumentResponse> list = documents.forStudent(studentId);
        if (list.stream().noneMatch(d -> d.receivedOn() != null)) {
            throw new BusinessRuleException("No document has been received for this student yet.");
        }
        AdmissionFormPrint print = forms.print(studentId);

        List<DocumentsProofPdf.Detail> details = new ArrayList<>();
        details.add(new DocumentsProofPdf.Detail("Student's name", print.student().fullName()));
        details.add(new DocumentsProofPdf.Detail("Admission no.", print.student().admissionNumber()));
        details.add(new DocumentsProofPdf.Detail("Class and section", print.className() == null
                ? "Not yet placed in a class" : print.className() + " – " + print.sectionName()));
        if (print.sessionName() != null) {
            details.add(new DocumentsProofPdf.Detail("Session", print.sessionName()));
        }

        List<DocumentsProofPdf.Line> lines = list.stream()
                // A document taken off the school's list shows only when this student has it on record.
                .filter(d -> !d.archived() || d.receivedOn() != null)
                .map(d -> new DocumentsProofPdf.Line(
                        d.name(),
                        switch (d.status()) {
                            case "RETURNED" -> "Returned";
                            case "RECEIVED" -> "Received";
                            default -> "Not received yet";
                        },
                        d.original() == null ? null : d.original() ? "Original" : "Copy",
                        day(d.receivedOn()),
                        d.receivedBy(),
                        day(d.returnedOn())))
                .toList();

        byte[] pdf = DocumentsProofPdf.write(letterheads.head(), print.student().fullName(), details, lines);
        return new ProofFile(com.schoolmanagement.people.admission.AdmissionFormPdfService.fileName(
                "Documents-Receipt", print.student().fullName(), print.student().admissionNumber()), pdf);
    }

    private static String day(LocalDate date) {
        return date == null ? null : DAY.format(date);
    }
}
