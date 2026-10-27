package com.schoolmanagement.leave.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Why leave was rejected: the person who asked sees it. */
public record LeaveDecisionRequest(
        @NotBlank(message = "Give a short reason") @Size(max = 255, message = "Keep the reason under 255 characters") String reason) {
}
