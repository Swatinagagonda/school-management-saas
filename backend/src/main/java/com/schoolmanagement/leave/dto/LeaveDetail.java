package com.schoolmanagement.leave.dto;

import java.time.Instant;

/** A request with its reason and the decision: for the person deciding, and for the person who asked. */
public record LeaveDetail(
        LeaveSummary summary,
        String reason,
        String decisionNote,
        String decidedBy,
        Instant decidedAt) {
}
