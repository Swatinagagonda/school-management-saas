package com.schoolmanagement.people.admission.dto;

import com.schoolmanagement.finance.dto.Letterhead;
import com.schoolmanagement.people.student.dto.StudentDetail;

import java.time.LocalDate;

/**
 * Everything one printed admission form needs, in one response: anyone who
 * may read the student may print it, without also needing the school's
 * settings for the header.
 *
 * @param className   the class this session, or null when not yet placed
 * @param sectionName likewise
 * @param rollNumber  likewise; may be null when placed without one
 * @param sessionName the session of that placement
 * @param printedOn   today, in the school's own time zone
 */
public record AdmissionFormPrint(
        Letterhead letterhead,
        StudentDetail student,
        String className,
        String sectionName,
        String rollNumber,
        String sessionName,
        LocalDate printedOn
) {
}
