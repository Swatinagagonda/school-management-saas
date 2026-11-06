package com.schoolmanagement.people.document;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.people.admission.AdmissionFormPdfService;
import com.schoolmanagement.people.document.dto.DocumentDtos.ReceiveDocumentRequest;
import com.schoolmanagement.people.document.dto.DocumentDtos.StudentDocumentResponse;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.platform.school.PrintLetterheadService;
import com.schoolmanagement.platform.school.SchoolClock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * A staff member's documents (owner, 2026-11-07), by the same rules as a student's: the school's Staff list,
 * received (original or copy, the day, who), or returned (originals only). Only the record: no numbers, never
 * an Aadhaar number, no scans. Only the school admin and principal see or change them (staff_document:manage).
 */
@Service
public class StaffDocumentService {

    /** The PDF and the name to save it under. */
    public record ProofFile(String fileName, byte[] pdf) {
    }

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    private final DocumentTypeRepository types;
    private final StaffDocumentRepository documents;
    private final StaffRepository staff;
    private final DocumentService shared;
    private final PrintLetterheadService letterheads;
    private final SchoolClock clock;

    public StaffDocumentService(DocumentTypeRepository types, StaffDocumentRepository documents, StaffRepository staff,
                                DocumentService shared, PrintLetterheadService letterheads, SchoolClock clock) {
        this.types = types;
        this.documents = documents;
        this.staff = staff;
        this.shared = shared;
        this.letterheads = letterheads;
        this.clock = clock;
    }

    /** Every document on the Staff list, received or not, then any archived one this person still has on record. */
    @Transactional(readOnly = true)
    public List<StudentDocumentResponse> forStaff(UUID staffId) {
        Staff member = findStaff(staffId);
        Map<Long, StaffDocument> recorded = documents.findForStaff(member.getId()).stream()
                .collect(Collectors.toMap(d -> d.getDocumentType().getId(), Function.identity()));
        List<StudentDocumentResponse> rows = new ArrayList<>();
        Set<Long> listed = new HashSet<>();
        for (DocumentType type : types.findByAudienceAndArchivedFalseOrderByDisplayOrderAscIdAsc(DocumentAudience.STAFF)) {
            listed.add(type.getId());
            rows.add(toResponse(type, recorded.get(type.getId())));
        }
        recorded.values().stream()
                .filter(d -> !listed.contains(d.getDocumentType().getId()))
                .forEach(d -> rows.add(toResponse(d.getDocumentType(), d)));
        return rows;
    }

    @Transactional
    public List<StudentDocumentResponse> receive(UUID staffId, UUID typeId, ReceiveDocumentRequest request) {
        Staff member = findStaff(staffId);
        DocumentType type = staffType(typeId);
        LocalDate on = request.receivedOn() != null ? request.receivedOn() : clock.today();
        if (on.isAfter(clock.today())) {
            throw new BusinessRuleException("A document cannot be received on a future day.");
        }
        StaffDocument document = documents.findByStaffIdAndDocumentTypeId(member.getId(), type.getId())
                .orElseGet(() -> new StaffDocument(member, type));
        document.receive(on, request.original(), shared.signedInName());
        documents.save(document);
        return forStaff(staffId);
    }

    @Transactional
    public List<StudentDocumentResponse> markReturned(UUID staffId, UUID typeId, LocalDate returnedOn) {
        Staff member = findStaff(staffId);
        DocumentType type = staffType(typeId);
        StaffDocument document = documents.findByStaffIdAndDocumentTypeId(member.getId(), type.getId())
                .orElseThrow(() -> new BusinessRuleException("%s was never received, so it cannot be returned."
                        .formatted(type.getName())));
        if (!document.isOriginal()) {
            throw new BusinessRuleException("Only an original is returned; a copy stays with the school.");
        }
        LocalDate on = returnedOn != null ? returnedOn : clock.today();
        if (on.isBefore(document.getReceivedOn()) || on.isAfter(clock.today())) {
            throw new BusinessRuleException("The return day must be between the day it was received and today.");
        }
        document.markReturned(on, shared.signedInName());
        documents.save(document);
        return forStaff(staffId);
    }

    /** The staff member's document receipt: Documents-Receipt-<name>-<employee no.>.pdf; once one is received. */
    @Transactional(readOnly = true)
    public ProofFile proof(UUID staffId) {
        Staff member = findStaff(staffId);
        List<StudentDocumentResponse> list = forStaff(staffId);
        if (list.stream().noneMatch(d -> d.receivedOn() != null)) {
            throw new BusinessRuleException("No document has been received from this staff member yet.");
        }
        List<DocumentsProofPdf.Detail> details = new ArrayList<>();
        details.add(new DocumentsProofPdf.Detail("Name", member.fullName()));
        details.add(new DocumentsProofPdf.Detail("Employee no.", member.getEmployeeNumber()));
        details.add(new DocumentsProofPdf.Detail("Designation", member.getDesignation()));
        if (member.getDepartment() != null && !member.getDepartment().isBlank()) {
            details.add(new DocumentsProofPdf.Detail("Department", member.getDepartment()));
        }
        List<DocumentsProofPdf.Line> lines = list.stream()
                .filter(d -> !d.archived() || d.receivedOn() != null)
                .map(d -> new DocumentsProofPdf.Line(d.name(),
                        switch (d.status()) {
                            case "RETURNED" -> "Returned";
                            case "RECEIVED" -> "Received";
                            default -> "Not received yet";
                        },
                        d.original() == null ? null : d.original() ? "Original" : "Copy",
                        day(d.receivedOn()), d.receivedBy(), day(d.returnedOn())))
                .toList();
        byte[] pdf = DocumentsProofPdf.write(letterheads.head(), member.fullName(), details, lines,
                "The school has received the documents marked below from this staff member.");
        return new ProofFile(AdmissionFormPdfService.fileName("Documents-Receipt", member.fullName(),
                member.getEmployeeNumber()), pdf);
    }

    private DocumentType staffType(UUID typeId) {
        DocumentType type = shared.findType(typeId);
        if (type.getAudience() != DocumentAudience.STAFF) {
            throw ResourceNotFoundException.of("Document", typeId);
        }
        return type;
    }

    private Staff findStaff(UUID id) {
        return staff.findByUuid(id).filter(s -> !s.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Staff", id));
    }

    private static StudentDocumentResponse toResponse(DocumentType type, StaffDocument document) {
        if (document == null) {
            return new StudentDocumentResponse(type.getUuid(), type.getName(), type.isArchived(), "NOT_RECEIVED",
                    null, null, null, null, null);
        }
        return new StudentDocumentResponse(type.getUuid(), type.getName(), type.isArchived(),
                document.getStatus().name(), document.isOriginal(), document.getReceivedOn(),
                document.getReceivedBy(), document.getReturnedOn(), document.getReturnedBy());
    }

    private static String day(LocalDate date) {
        return date == null ? null : DAY.format(date);
    }
}
