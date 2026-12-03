-- ==========================================================================
-- V72 -- The campus limit, step 3 of the branch admin plan: classes and the
-- school day (owner, 2026-12-01). The same central rule as V70: nothing
-- changes unless the request belongs to an admin of one campus.
--
-- What a branch admin sees:
--   * Classes of their campus, and classes shared by every campus (no
--     campus). They cannot change or add a shared class (that changes every
--     campus); a class they add goes into their campus.
--   * Holidays and period timings of their campus and the school-wide ones;
--     the same rule for changes.
--   * Everything else follows what it belongs to, through the rules already
--     on those tables: a section through its class; enrolments, attendance,
--     marks, remarks, corrections, documents and families through the
--     student; staff attendance and documents through the staff member;
--     homework, timetable and teacher assignments through the class or
--     section; leave through the student or staff member.
-- Each rule is RESTRICTIVE: it narrows the school wall, never widens it.
-- ==========================================================================

-- Classes, holidays, period timings: their campus, or shared (no campus).
CREATE POLICY campus_limit ON school_classes AS RESTRICTIVE
    USING      (current_campus() IS NULL OR campus_id IS NULL OR campus_id = current_campus())
    WITH CHECK (current_campus() IS NULL OR campus_id = current_campus());
CREATE TRIGGER trg_school_classes_campus_default BEFORE INSERT ON school_classes
    FOR EACH ROW EXECUTE FUNCTION campus_default();

CREATE POLICY campus_limit ON holidays AS RESTRICTIVE
    USING      (current_campus() IS NULL OR campus_id IS NULL OR campus_id = current_campus())
    WITH CHECK (current_campus() IS NULL OR campus_id = current_campus());
CREATE TRIGGER trg_holidays_campus_default BEFORE INSERT ON holidays
    FOR EACH ROW EXECUTE FUNCTION campus_default();

CREATE POLICY campus_limit ON period_slots AS RESTRICTIVE
    USING      (current_campus() IS NULL OR campus_id IS NULL OR campus_id = current_campus())
    WITH CHECK (current_campus() IS NULL OR campus_id = current_campus());
CREATE TRIGGER trg_period_slots_campus_default BEFORE INSERT ON period_slots
    FOR EACH ROW EXECUTE FUNCTION campus_default();

-- Through the class.
CREATE POLICY campus_limit ON sections AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM school_classes c WHERE c.id = sections.class_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM school_classes c WHERE c.id = sections.class_id
                                                    AND c.campus_id = current_campus()));
CREATE POLICY campus_limit ON class_subjects AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM school_classes c WHERE c.id = class_subjects.class_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM school_classes c WHERE c.id = class_subjects.class_id
                                                    AND c.campus_id = current_campus()));
CREATE POLICY campus_limit ON exam_schedules AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM school_classes c WHERE c.id = exam_schedules.class_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM school_classes c WHERE c.id = exam_schedules.class_id));
CREATE POLICY campus_limit ON homework AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM school_classes c WHERE c.id = homework.class_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM school_classes c WHERE c.id = homework.class_id));

-- Through the section.
CREATE POLICY campus_limit ON homework_sections AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM sections s WHERE s.id = homework_sections.section_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM sections s WHERE s.id = homework_sections.section_id));
CREATE POLICY campus_limit ON teacher_assignments AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM sections s WHERE s.id = teacher_assignments.section_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM sections s WHERE s.id = teacher_assignments.section_id));
CREATE POLICY campus_limit ON timetable_entries AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM sections s WHERE s.id = timetable_entries.section_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM sections s WHERE s.id = timetable_entries.section_id));

-- Through the student.
CREATE POLICY campus_limit ON enrollments AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = enrollments.student_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = enrollments.student_id));
CREATE POLICY campus_limit ON attendance_records AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = attendance_records.student_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = attendance_records.student_id));
CREATE POLICY campus_limit ON exam_results AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = exam_results.student_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = exam_results.student_id));
CREATE POLICY campus_limit ON exam_student_remarks AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = exam_student_remarks.student_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = exam_student_remarks.student_id));
CREATE POLICY campus_limit ON mark_corrections AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = mark_corrections.student_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = mark_corrections.student_id));
CREATE POLICY campus_limit ON student_documents AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = student_documents.student_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = student_documents.student_id));
CREATE POLICY campus_limit ON student_guardian AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = student_guardian.student_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = student_guardian.student_id));

-- Through the staff member.
CREATE POLICY campus_limit ON staff_attendance AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM staff s WHERE s.id = staff_attendance.staff_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM staff s WHERE s.id = staff_attendance.staff_id));
CREATE POLICY campus_limit ON staff_documents AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM staff s WHERE s.id = staff_documents.staff_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM staff s WHERE s.id = staff_documents.staff_id));

-- Leave: a student's through the student, a staff member's through the staff member.
CREATE POLICY campus_limit ON leave_requests AS RESTRICTIVE
    USING      (current_campus() IS NULL OR (
                    (leave_requests.student_id IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = leave_requests.student_id))
                AND (leave_requests.staff_id IS NULL OR EXISTS (SELECT 1 FROM staff s WHERE s.id = leave_requests.staff_id))))
    WITH CHECK (current_campus() IS NULL OR (
                    (leave_requests.student_id IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = leave_requests.student_id))
                AND (leave_requests.staff_id IS NULL OR EXISTS (SELECT 1 FROM staff s WHERE s.id = leave_requests.staff_id))));
