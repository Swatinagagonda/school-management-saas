package com.schoolmanagement.leave;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long> {

    Optional<LeaveRequest> findByUuid(UUID uuid);

    /** Staff requests of these statuses, oldest first: the order they are dealt with. */
    @Query("SELECT r FROM LeaveRequest r WHERE r.kind = com.schoolmanagement.leave.LeaveKind.STAFF "
            + "AND r.status IN :statuses ORDER BY r.fromDate, r.createdAt")
    List<LeaveRequest> findStaffByStatuses(@Param("statuses") Collection<LeaveStatus> statuses);

    /** One person's requests, newest first. */
    @Query("SELECT r FROM LeaveRequest r WHERE r.staff.id = :staffId ORDER BY r.fromDate DESC, r.createdAt DESC")
    List<LeaveRequest> findForStaff(@Param("staffId") Long staffId);

    /** Student requests of these statuses, oldest first. */
    @Query("SELECT r FROM LeaveRequest r WHERE r.kind = com.schoolmanagement.leave.LeaveKind.STUDENT "
            + "AND r.status IN :statuses ORDER BY r.fromDate, r.createdAt")
    List<LeaveRequest> findStudentByStatuses(@Param("statuses") Collection<LeaveStatus> statuses);

    /** One child's requests, newest first. */
    @Query("SELECT r FROM LeaveRequest r WHERE r.student.id = :studentId ORDER BY r.fromDate DESC, r.createdAt DESC")
    List<LeaveRequest> findForStudent(@Param("studentId") Long studentId);

    /** Waiting or approved student leave touching a range: for overlaps and clashes. */
    @Query("SELECT r FROM LeaveRequest r WHERE r.kind = com.schoolmanagement.leave.LeaveKind.STUDENT "
            + "AND r.status IN (com.schoolmanagement.leave.LeaveStatus.REQUESTED, com.schoolmanagement.leave.LeaveStatus.APPROVED) "
            + "AND r.fromDate <= :to AND r.toDate >= :from")
    List<LeaveRequest> findLiveStudentTouching(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Approved student leave covering a day, for these children: the register pre-fills them as Excused. */
    @Query("SELECT r FROM LeaveRequest r WHERE r.kind = com.schoolmanagement.leave.LeaveKind.STUDENT "
            + "AND r.status = com.schoolmanagement.leave.LeaveStatus.APPROVED AND r.student.id IN :studentIds "
            + "AND r.fromDate <= :day AND COALESCE(r.cutShortOn, r.toDate) >= :day")
    List<LeaveRequest> findApprovedStudentOn(@Param("studentIds") Collection<Long> studentIds, @Param("day") LocalDate day);

    /** Approved staff leave covering a day for this person: a class teacher away. */
    @Query("SELECT COUNT(r) > 0 FROM LeaveRequest r WHERE r.kind = com.schoolmanagement.leave.LeaveKind.STAFF "
            + "AND r.status = com.schoolmanagement.leave.LeaveStatus.APPROVED AND r.staff.id = :staffId "
            + "AND r.fromDate <= :day AND COALESCE(r.cutShortOn, r.toDate) >= :day")
    boolean isStaffOnLeave(@Param("staffId") Long staffId, @Param("day") LocalDate day);

    /** Waiting or approved staff leave touching a range: for overlaps and clashes. */
    @Query("SELECT r FROM LeaveRequest r WHERE r.kind = com.schoolmanagement.leave.LeaveKind.STAFF "
            + "AND r.status IN (com.schoolmanagement.leave.LeaveStatus.REQUESTED, com.schoolmanagement.leave.LeaveStatus.APPROVED) "
            + "AND r.fromDate <= :to AND r.toDate >= :from")
    List<LeaveRequest> findLiveStaffTouching(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
