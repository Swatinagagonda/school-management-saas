package com.schoolmanagement.people.enquiry.dto;

import com.schoolmanagement.people.enquiry.EnquiryStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Moving an enquiry on.
 *
 * @param visitOn   required for VISIT_BOOKED
 * @param visitTime optional, with VISIT_BOOKED
 * @param reason    required for CLOSED
 */
public record EnquiryStatusRequest(
        @NotNull(message = "Choose the new status") EnquiryStatus status,
        LocalDate visitOn,
        LocalTime visitTime,
        @Size(max = 255, message = "The reason cannot exceed 255 characters") String reason
) {
}
