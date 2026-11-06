package com.schoolmanagement.people.document;

import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.UUID;

/**
 * That a student's document was received: when, by whom, original or copy; and, for an original, when it
 * was returned. Only the record, never the document's number or a scan (owner, 2026-11-06).
 */
@Entity
@Table(name = "student_documents")
public class StudentDocument extends TenantAware {

    public enum Status { RECEIVED, RETURNED }

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_type_id", nullable = false, updatable = false)
    private DocumentType documentType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    private Status status;

    @Column(name = "original", nullable = false)
    private boolean original;

    @Column(name = "received_on", nullable = false)
    private LocalDate receivedOn;

    @Column(name = "received_by", nullable = false, length = 150)
    private String receivedBy;

    @Column(name = "returned_on")
    private LocalDate returnedOn;

    @Column(name = "returned_by", length = 150)
    private String returnedBy;

    protected StudentDocument() {
    }

    public StudentDocument(Student student, DocumentType documentType) {
        this.student = student;
        this.documentType = documentType;
    }

    /** Received (again, when it was recorded wrongly): any earlier return is cleared. */
    public void receive(LocalDate on, boolean original, String by) {
        this.status = Status.RECEIVED;
        this.receivedOn = on;
        this.original = original;
        this.receivedBy = by;
        this.returnedOn = null;
        this.returnedBy = null;
    }

    public void markReturned(LocalDate on, String by) {
        this.status = Status.RETURNED;
        this.returnedOn = on;
        this.returnedBy = by;
    }

    public UUID getUuid() {
        return uuid;
    }

    public Student getStudent() {
        return student;
    }

    public DocumentType getDocumentType() {
        return documentType;
    }

    public Status getStatus() {
        return status;
    }

    public boolean isOriginal() {
        return original;
    }

    public LocalDate getReceivedOn() {
        return receivedOn;
    }

    public String getReceivedBy() {
        return receivedBy;
    }

    public LocalDate getReturnedOn() {
        return returnedOn;
    }

    public String getReturnedBy() {
        return returnedBy;
    }
}
