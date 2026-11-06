package com.schoolmanagement.people.student;

import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Data access for {@link Student}.
 *
 * <p>Tenant filtering is automatic: none of these methods mentions school_id,
 * and none needs to. Hibernate's {@code @TenantId} adds the predicate and a
 * PostgreSQL policy enforces it independently.
 *
 * <p>{@code JpaSpecificationExecutor} supplies the dynamic filtering the list
 * screen needs. Building one query per combination of filters would mean
 * sixteen near-identical methods; a Specification composes them instead.
 */
public interface StudentRepository
        extends JpaRepository<Student, Long>, JpaSpecificationExecutor<Student> {

    Optional<Student> findByUuid(UUID uuid);

    Optional<Student> findByAdmissionNumber(String admissionNumber);

    boolean existsByAdmissionNumber(String admissionNumber);

    /** Children born on these days: the bulk admission's "already in the school?" check. */
    List<Student> findByDateOfBirthInAndDeletedAtIsNull(java.util.Collection<java.time.LocalDate> datesOfBirth);

    /**
     * Paged search.
     *
     * <p>The entity graph fetches the campus in the same query. Without it,
     * rendering the campus name on a page of 20 students costs 20 extra
     * queries -- the classic N+1, on the most-visited screen in the product.
     */
    @Override
    @EntityGraph(attributePaths = "campus")
    Page<Student> findAll(Specification<Student> specification, Pageable pageable);

    /** Counts towards the plan's student allowance. */
    long countByStatusAndDeletedAtIsNull(StudentStatus status);

    /** Active students per gender, for the dashboard. */
    @Query("SELECT s.gender, COUNT(s) FROM Student s WHERE s.deletedAt IS NULL "
            + "AND s.status = com.schoolmanagement.people.student.StudentStatus.ACTIVE GROUP BY s.gender")
    List<Object[]> countActiveByGender();

    /**
     * Whether this account belongs to a student currently at the school.
     *
     * <p>Asked on every request a student account makes. Phrased as a
     * positive -- "is there an active student behind this login" -- so that if
     * the tenant were ever missing, the answer is no and the login is refused,
     * rather than "no inactive student found" and the login is let through.
     */
    @Query("SELECT COUNT(s) > 0 FROM Student s WHERE s.user.id = :userId "
            + "AND s.deletedAt IS NULL "
            + "AND s.status = com.schoolmanagement.people.student.StudentStatus.ACTIVE")
    boolean existsActiveWithUserId(@Param("userId") Long userId);

    /** Whether this account is a student's login, in any state. */
    boolean existsByUserId(Long userId);

    /** The student whose own login this is, if not archived. */
    @Query("SELECT s FROM Student s WHERE s.user.id = :userId AND s.deletedAt IS NULL")
    Optional<Student> findLiveByUserId(@Param("userId") Long userId);

    /**
     * The student list report (DSH-7), streamed.
     *
     * <p>Three things here are deliberate.
     *
     * <p><strong>It selects columns, not entities.</strong> A report renders
     * text; loading a managed {@code Student} per row would fill the
     * persistence context with objects nobody mutates, which is the one thing
     * a streaming export must not do.
     *
     * <p><strong>The enrolment is joined, not looked up.</strong> Class and
     * section live on the enrolment for the session, so fetching them per
     * student would be an N+1 across the whole school -- on the export most
     * likely to be run against every student at once.
     *
     * <p><strong>The join is a LEFT join.</strong> A student who has been
     * admitted but not yet placed in a class still belongs on the school's
     * student list; an inner join would silently omit exactly the students an
     * administrator is looking for when they run this in September.
     *
     * <p>The fetch size keeps the driver from materialising the whole result
     * before the first row: without it PostgreSQL's JDBC driver buffers
     * everything and the stream is a list wearing a disguise.
     */
    @QueryHints(@QueryHint(name = "org.hibernate.fetchSize", value = "200"))
    @Query("SELECT s.admissionNumber, s.firstName, s.lastName, s.gender, s.status, "
            + "s.admissionDate, s.phone, c.name, sec.name, e.rollNumber "
            + "FROM Student s "
            + "LEFT JOIN Enrollment e ON e.student = s AND e.session.id = :sessionId "
            + "AND e.status = com.schoolmanagement.people.enrollment.EnrollmentStatus.ENROLLED "
            + "LEFT JOIN e.schoolClass c "
            + "LEFT JOIN e.section sec "
            + "WHERE s.deletedAt IS NULL "
            + "ORDER BY s.admissionNumber")
    Stream<Object[]> streamForReport(@Param("sessionId") Long sessionId);

    /**
     * Students admitted in a range, with their class and section this session
     * and their primary parent's phone: the admissions report. LEFT joins, so
     * a child not yet placed, or with no parent on file, is still listed.
     */
    @Query("SELECT s.admissionNumber, s.firstName, s.lastName, s.gender, s.dateOfBirth, "
            + "c.name, sec.name, s.admissionDate, s.previousSchool, g.phone "
            + "FROM Student s "
            + "LEFT JOIN Enrollment e ON e.student = s AND e.session.id = :sessionId "
            + "AND e.status = com.schoolmanagement.people.enrollment.EnrollmentStatus.ENROLLED "
            + "LEFT JOIN e.schoolClass c "
            + "LEFT JOIN e.section sec "
            + "LEFT JOIN StudentGuardian sg ON sg.student = s AND sg.primary = true "
            + "LEFT JOIN sg.guardian g "
            + "WHERE s.deletedAt IS NULL AND s.admissionDate BETWEEN :from AND :to "
            + "ORDER BY s.admissionDate, s.admissionNumber")
    List<Object[]> findAdmittedBetween(@Param("sessionId") Long sessionId,
                                       @Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Everyone with a stored photo, for the one-off metadata clean-up. */
    List<Student> findAllByPhotoUrlIsNotNull();

    // Whether a student has a real school history, so may not be archived (owner, 2026-11-06): only a record
    // made by mistake, with no fee bills, marks or attendance, can be. Real students are marked as left.

    @Query("SELECT COUNT(i) > 0 FROM Invoice i WHERE i.student.id = :studentId")
    boolean hasFeeBills(@Param("studentId") Long studentId);

    @Query("SELECT COUNT(r) > 0 FROM ExamResult r WHERE r.student.id = :studentId")
    boolean hasMarks(@Param("studentId") Long studentId);

    @Query("SELECT COUNT(a) > 0 FROM AttendanceRecord a WHERE a.student.id = :studentId")
    boolean hasAttendance(@Param("studentId") Long studentId);
}
