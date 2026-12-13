package com.schoolmanagement.people.certificate;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface StudentCertificateRepository extends JpaRepository<StudentCertificate, Long> {

    Optional<StudentCertificate> findByUuid(UUID uuid);

    /** The same award for the same student and period, not cancelled: issuing it again would be a duplicate. */
    @Query("""
            SELECT COUNT(c) > 0 FROM StudentCertificate c
            WHERE c.student.id = :studentId AND c.kind = :kind AND LOWER(c.title) = LOWER(:title)
              AND c.cancelledOn IS NULL
              AND ((c.periodFrom IS NULL AND :hasPeriod = FALSE) OR (c.periodFrom = :from AND c.periodTo = :to))
            """)
    boolean alreadyHas(@Param("studentId") Long studentId, @Param("kind") CertificateKind kind,
                       @Param("title") String title, @Param("hasPeriod") boolean hasPeriod,
                       @Param("from") LocalDate from, @Param("to") LocalDate to);

    /**
     * The issue history, newest first: by the student's name, the serial or the title, the awards, and the dates
     * issued. Every filter is always given (the service fills in "anything"), so no value is ever empty. The school
     * wall and the campus limit apply in the database.
     */
    @Query("""
            SELECT c FROM StudentCertificate c
            WHERE (LOWER(c.studentName) LIKE :text OR LOWER(c.serial) LIKE :text OR LOWER(c.title) LIKE :text)
              AND c.kind IN :kinds
              AND c.issuedOn BETWEEN :from AND :to
              AND (:withCancelled = TRUE OR c.cancelledOn IS NULL)
            ORDER BY c.issuedOn DESC, c.serial DESC
            """)
    Page<StudentCertificate> search(@Param("text") String text, @Param("kinds") Collection<CertificateKind> kinds,
                                    @Param("from") LocalDate from, @Param("to") LocalDate to,
                                    @Param("withCancelled") boolean withCancelled, Pageable pageable);
}
