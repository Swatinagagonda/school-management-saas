package com.schoolmanagement.leave.dto;

import java.util.List;

/**
 * Student leave for the person deciding: the classes they are class teacher
 * of (so their dashboard card shows even with nothing waiting) and the
 * requests they decide. Rows only: never the reason.
 */
public record StudentLeaveBoard(List<String> classTeacherOf, List<LeaveSummary> requests) {
}
