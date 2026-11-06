package com.schoolmanagement.people.document;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.DuplicateResourceException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.document.dto.DocumentDtos.DocumentTypeResponse;
import com.schoolmanagement.people.document.dto.DocumentDtos.ReceiveDocumentRequest;
import com.schoolmanagement.people.document.dto.DocumentDtos.StudentDocumentResponse;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Documents received (owner, 2026-11-06): each school's own list of documents, and for each student whether
 * one was received, when, by whom, original or copy, and when an original went back. Only the record: no
 * document numbers and no scans. A document a student's record uses is archived, never deleted.
 */
@Service
public class DocumentService {

    /** Every school starts with these; each can rename, reorder, remove or add. */
    public static final List<String> STARTING_LIST = List.of(
            "Previous school TC", "Aadhaar card", "Birth certificate", "Study certificate",
            "Marks card", "Caste certificate", "Photos");

    /** Every school's staff list starts with these (owner, 2026-11-07). */
    public static final List<String> STAFF_STARTING_LIST = List.of(
            "Aadhaar card", "PAN card", "Educational certificates", "Experience or relieving letter",
            "Bank passbook copy", "Passport photos");

    private final DocumentTypeRepository types;
    private final StudentDocumentRepository documents;
    private final StaffDocumentRepository staffDocuments;
    private final StudentRepository students;
    private final UserRepository users;
    private final CurrentUser currentUser;
    private final SchoolClock clock;

    public DocumentService(DocumentTypeRepository types, StudentDocumentRepository documents,
                           StaffDocumentRepository staffDocuments, StudentRepository students, UserRepository users,
                           CurrentUser currentUser, SchoolClock clock) {
        this.types = types;
        this.documents = documents;
        this.staffDocuments = staffDocuments;
        this.students = students;
        this.users = users;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    // =====================================================================
    // The school's list (Settings)
    // =====================================================================

    /** The students' list. */
    @Transactional(readOnly = true)
    public List<DocumentTypeResponse> list() {
        return list(DocumentAudience.STUDENT);
    }

    @Transactional(readOnly = true)
    public List<DocumentTypeResponse> list(DocumentAudience audience) {
        return active(audience).stream().map(DocumentService::toResponse).toList();
    }

    /** Added to the students' list. */
    @Transactional
    public DocumentTypeResponse add(String name) {
        return add(name, DocumentAudience.STUDENT);
    }

    @Transactional
    public DocumentTypeResponse add(String name, DocumentAudience audience) {
        List<DocumentType> current = active(audience);
        requireUniqueName(current, name.trim(), null);
        int last = current.stream().mapToInt(DocumentType::getDisplayOrder).max().orElse(0);
        return toResponse(types.save(new DocumentType(name.trim(), last + 1, audience)));
    }

    @Transactional
    public DocumentTypeResponse rename(UUID id, String name) {
        DocumentType type = findType(id);
        requireUniqueName(active(type.getAudience()), name.trim(), type);
        type.setName(name.trim());
        return toResponse(types.save(type));
    }

    /** Off the list: deleted when no student has it recorded, otherwise archived so their record keeps it. */
    @Transactional
    public void remove(UUID id) {
        DocumentType type = findType(id);
        if (documents.existsByDocumentTypeId(type.getId()) || staffDocuments.existsByDocumentTypeId(type.getId())) {
            type.archive();
            types.save(type);
        } else {
            types.delete(type);
        }
    }

    @Transactional
    public List<DocumentTypeResponse> reorder(List<UUID> ids) {
        return reorder(ids, DocumentAudience.STUDENT);
    }

    @Transactional
    public List<DocumentTypeResponse> reorder(List<UUID> ids, DocumentAudience audience) {
        Map<UUID, DocumentType> byId = active(audience).stream()
                .collect(Collectors.toMap(DocumentType::getUuid, Function.identity()));
        if (ids.size() != byId.size() || !byId.keySet().equals(new HashSet<>(ids))) {
            throw new BusinessRuleException("The new order must list every document once.");
        }
        for (int i = 0; i < ids.size(); i++) {
            byId.get(ids.get(i)).setDisplayOrder(i + 1);
        }
        types.saveAll(byId.values());
        return list(audience);
    }

    private List<DocumentType> active(DocumentAudience audience) {
        return types.findByAudienceAndArchivedFalseOrderByDisplayOrderAscIdAsc(audience);
    }

    // =====================================================================
    // One student's documents
    // =====================================================================

    /** Every document on the list, received or not, then any archived one this student still has on record. */
    @Transactional(readOnly = true)
    public List<StudentDocumentResponse> forStudent(UUID studentId) {
        Student student = findStudent(studentId);
        Map<Long, StudentDocument> recorded = documents.findForStudent(student.getId()).stream()
                .collect(Collectors.toMap(document -> document.getDocumentType().getId(), Function.identity()));
        List<StudentDocumentResponse> rows = new ArrayList<>();
        Set<Long> listed = new HashSet<>();
        for (DocumentType type : active(DocumentAudience.STUDENT)) {
            listed.add(type.getId());
            rows.add(toResponse(type, recorded.get(type.getId())));
        }
        recorded.values().stream()
                .filter(document -> !listed.contains(document.getDocumentType().getId()))
                .forEach(document -> rows.add(toResponse(document.getDocumentType(), document)));
        return rows;
    }

    /** Received on a day (today if not given), original or copy, by the person signed in. */
    @Transactional
    public List<StudentDocumentResponse> receive(UUID studentId, UUID typeId, ReceiveDocumentRequest request) {
        Student student = findStudent(studentId);
        DocumentType type = findType(typeId);
        if (type.getAudience() != DocumentAudience.STUDENT) {
            throw ResourceNotFoundException.of("Document", typeId);
        }
        LocalDate on = request.receivedOn() != null ? request.receivedOn() : clock.today();
        if (on.isAfter(clock.today())) {
            throw new BusinessRuleException("A document cannot be received on a future day.");
        }
        StudentDocument document = documents.findByStudentIdAndDocumentTypeId(student.getId(), type.getId())
                .orElseGet(() -> new StudentDocument(student, type));
        document.receive(on, request.original(), signedInName());
        documents.save(document);
        return forStudent(studentId);
    }

    /** An original given back to the family, on a day (today if not given), by the person signed in. */
    @Transactional
    public List<StudentDocumentResponse> markReturned(UUID studentId, UUID typeId, LocalDate returnedOn) {
        Student student = findStudent(studentId);
        DocumentType type = findType(typeId);
        StudentDocument document = documents.findByStudentIdAndDocumentTypeId(student.getId(), type.getId())
                .orElseThrow(() -> new BusinessRuleException("%s was never received, so it cannot be returned."
                        .formatted(type.getName())));
        if (!document.isOriginal()) {
            throw new BusinessRuleException("Only an original is returned; a copy stays with the school.");
        }
        LocalDate on = returnedOn != null ? returnedOn : clock.today();
        if (on.isBefore(document.getReceivedOn()) || on.isAfter(clock.today())) {
            throw new BusinessRuleException("The return day must be between the day it was received and today.");
        }
        document.markReturned(on, signedInName());
        documents.save(document);
        return forStudent(studentId);
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    String signedInName() {
        Long id = currentUser.id();
        return id == null ? "Unknown" : users.findById(id).map(user -> user.fullName()).orElse("Unknown");
    }

    DocumentType findType(UUID id) {
        return types.findByUuid(id).orElseThrow(() -> ResourceNotFoundException.of("Document", id));
    }

    private Student findStudent(UUID id) {
        return students.findByUuid(id)
                .filter(student -> !student.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Student", id));
    }

    private static void requireUniqueName(List<DocumentType> current, String name, DocumentType except) {
        if (name.isEmpty()) {
            throw new BusinessRuleException("Give the document a name.");
        }
        boolean taken = current.stream()
                .anyMatch(type -> type != except && type.getName().equalsIgnoreCase(name));
        if (taken) {
            throw DuplicateResourceException.of("Document", "name", name);
        }
    }

    private static DocumentTypeResponse toResponse(DocumentType type) {
        return new DocumentTypeResponse(type.getUuid(), type.getName(), type.getDisplayOrder());
    }

    static StudentDocumentResponse toResponse(DocumentType type, StudentDocument document) {
        if (document == null) {
            return new StudentDocumentResponse(type.getUuid(), type.getName(), type.isArchived(), "NOT_RECEIVED",
                    null, null, null, null, null);
        }
        return new StudentDocumentResponse(type.getUuid(), type.getName(), type.isArchived(),
                document.getStatus().name(), document.isOriginal(), document.getReceivedOn(),
                document.getReceivedBy(), document.getReturnedOn(), document.getReturnedBy());
    }
}
