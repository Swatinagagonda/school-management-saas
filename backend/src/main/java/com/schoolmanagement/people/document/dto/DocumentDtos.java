package com.schoolmanagement.people.document.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** The requests and answers of Documents received (owner, 2026-11-06). */
public final class DocumentDtos {

    private DocumentDtos() {
    }

    /** One document on the school's list. */
    public record DocumentTypeResponse(UUID id, String name, int displayOrder) {
    }

    public record DocumentTypeRequest(
            @NotBlank(message = "Give the document a name") @Size(max = 100) String name) {
    }

    /** The school's document list in its new order, every document once. */
    public record DocumentOrderRequest(@NotNull List<UUID> ids) {
    }

    /**
     * One document for one student. {@code status} is NOT_RECEIVED, RECEIVED or RETURNED; the dates and names
     * are empty until then. {@code archived}: no longer on the school's list, shown because this student has it.
     */
    public record StudentDocumentResponse(
            UUID documentTypeId,
            String name,
            boolean archived,
            String status,
            Boolean original,
            LocalDate receivedOn,
            String receivedBy,
            LocalDate returnedOn,
            String returnedBy) {
    }

    /** Received on a day (today if not given), as an original or a copy. */
    public record ReceiveDocumentRequest(
            LocalDate receivedOn,
            @NotNull(message = "Say whether it is the original or a copy") Boolean original) {
    }

    /** An original given back on a day (today if not given). */
    public record ReturnDocumentRequest(LocalDate returnedOn) {
    }
}
