package com.schoolmanagement.people.enquiry;

import com.schoolmanagement.academics.schoolclass.SchoolClass;
import com.schoolmanagement.academics.schoolclass.SchoolClassRepository;
import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.numbering.NumberSequenceService;
import com.schoolmanagement.people.enquiry.dto.EnquiryCounts;
import com.schoolmanagement.people.enquiry.dto.EnquiryRequest;
import com.schoolmanagement.people.enquiry.dto.EnquiryResponse;
import com.schoolmanagement.people.enquiry.dto.EnquiryStatusRequest;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.people.student.dto.StudentRequest;
import com.schoolmanagement.platform.school.SchoolClock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Admission enquiries: recording them, following them up, and admitting from
 * one.
 *
 * <p>The way an enquiry moves:
 *
 * <pre>
 *   NEW ──► CONTACTED ──► VISIT_BOOKED ──► ADMITTED (only by admitting)
 *    │          │              │
 *    └──────────┴──────────────┴──► CLOSED ──► NEW (reopened)
 * </pre>
 *
 * Any open enquiry may also go back to Contacted (a visit that did not
 * happen), and a booked visit may be booked again for another day.
 */
@Service
public class EnquiryService {

    private static final Logger log = LoggerFactory.getLogger(EnquiryService.class);

    /** The prefix on enquiry numbers: {@code ENQ-2026-000001}. */
    static final String NUMBER_PREFIX = "ENQ";

    private final EnquiryRepository enquiries;
    private final SchoolClassRepository classes;
    private final StudentRepository students;
    private final StudentService studentService;
    private final NumberSequenceService numbers;
    private final SchoolClock clock;

    public EnquiryService(EnquiryRepository enquiries,
                          SchoolClassRepository classes,
                          StudentRepository students,
                          StudentService studentService,
                          NumberSequenceService numbers,
                          SchoolClock clock) {
        this.enquiries = enquiries;
        this.classes = classes;
        this.students = students;
        this.studentService = studentService;
        this.numbers = numbers;
        this.clock = clock;
    }

    // =====================================================================
    // Read
    // =====================================================================

    @Transactional(readOnly = true)
    public PageResponse<EnquiryResponse> list(String search, EnquiryStatus status, UUID classId, Pageable pageable) {
        return list(search, status, classId, false, pageable);
    }

    /** With {@code open}: only enquiries still being followed up. */
    @Transactional(readOnly = true)
    public PageResponse<EnquiryResponse> list(String search, EnquiryStatus status, UUID classId, boolean open,
                                              Pageable pageable) {
        Specification<Enquiry> spec = Specification.allOf(Stream.of(
                        EnquirySpecifications.hasStatus(status),
                        EnquirySpecifications.onlyOpen(open),
                        EnquirySpecifications.forClass(classId),
                        EnquirySpecifications.matching(search))
                .filter(Objects::nonNull)
                .toList());
        return PageResponse.from(enquiries.findAll(spec, pageable), this::toResponse);
    }

    @Transactional(readOnly = true)
    public EnquiryCounts counts() {
        Map<EnquiryStatus, Long> byStatus = new EnumMap<>(EnquiryStatus.class);
        for (EnquiryStatus status : EnquiryStatus.values()) {
            byStatus.put(status, 0L);
        }
        for (Object[] row : enquiries.countByStatus()) {
            byStatus.put((EnquiryStatus) row[0], (Long) row[1]);
        }
        long open = byStatus.entrySet().stream()
                .filter(e -> e.getKey().isOpen())
                .mapToLong(Map.Entry::getValue)
                .sum();
        return new EnquiryCounts(byStatus, open);
    }

    @Transactional(readOnly = true)
    public EnquiryResponse get(UUID id) {
        return toResponse(find(id));
    }

    // =====================================================================
    // Write
    // =====================================================================

    @Transactional
    public EnquiryResponse create(EnquiryRequest request) {
        Enquiry enquiry = new Enquiry(numbers.next(NumberSequenceService.ENQUIRY, NUMBER_PREFIX), request.source());
        apply(enquiry, request);
        Enquiry saved = enquiries.save(enquiry);
        log.info("Recorded enquiry {} ({})", saved.getId(), saved.getEnquiryNumber());
        return toResponse(saved);
    }

    /** Correcting the details. An admitted enquiry is a record of what happened and stays as it is. */
    @Transactional
    public EnquiryResponse update(UUID id, EnquiryRequest request) {
        Enquiry enquiry = find(id);
        if (enquiry.getStatus() == EnquiryStatus.ADMITTED) {
            throw new BusinessRuleException("This enquiry has been admitted; change the student's record instead");
        }
        enquiry.setSource(request.source());
        apply(enquiry, request);
        return toResponse(enquiry);
    }

    @Transactional
    public EnquiryResponse changeStatus(UUID id, EnquiryStatusRequest request) {
        Enquiry enquiry = find(id);
        EnquiryStatus from = enquiry.getStatus();
        EnquiryStatus to = request.status();

        if (to == EnquiryStatus.ADMITTED) {
            throw new BusinessRuleException("An enquiry becomes Admitted by admitting the child, not by choosing it");
        }
        if (from == EnquiryStatus.ADMITTED) {
            throw new BusinessRuleException("This enquiry has already been admitted");
        }
        if (from == EnquiryStatus.CLOSED && to != EnquiryStatus.NEW) {
            throw new BusinessRuleException("A closed enquiry must be reopened before it is followed up again");
        }
        if (to == EnquiryStatus.NEW && from != EnquiryStatus.CLOSED) {
            throw new BusinessRuleException("Only a closed enquiry can be reopened as New");
        }
        if (to == from && to != EnquiryStatus.VISIT_BOOKED) {
            throw new BusinessRuleException("The enquiry is already " + label(to));
        }

        switch (to) {
            case VISIT_BOOKED -> {
                if (request.visitOn() == null) {
                    throw new BusinessRuleException("Choose the day of the visit");
                }
                if (request.visitOn().isBefore(clock.today())) {
                    throw new BusinessRuleException("The visit cannot be booked for a day that has passed");
                }
                enquiry.bookVisit(request.visitOn(), request.visitTime());
            }
            case CLOSED -> {
                String reason = request.reason() == null ? "" : request.reason().trim();
                if (reason.isEmpty()) {
                    throw new BusinessRuleException("Say why the enquiry is being closed");
                }
                enquiry.moveTo(to, reason);
            }
            default -> enquiry.moveTo(to, null);
        }
        log.info("Enquiry {} moved from {} to {}", enquiry.getId(), from, to);
        return toResponse(enquiry);
    }

    /**
     * Admits the child through the normal admission, and marks the enquiry
     * admitted in the same transaction: both happen, or neither does.
     *
     * <p>The enquiry is locked first, so two clerks admitting from it at once
     * are served in turn and the second is refused rather than creating a
     * second student. The unique student link in the database backs this up.
     */
    @Transactional
    public StudentDetail admit(UUID id, StudentRequest request) {
        Enquiry enquiry = enquiries.findByUuidForUpdate(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Enquiry", id));
        if (enquiry.getStatus() == EnquiryStatus.ADMITTED) {
            throw new BusinessRuleException("This enquiry has already been admitted as %s"
                    .formatted(enquiry.getStudent().getAdmissionNumber()));
        }
        if (enquiry.getStatus() == EnquiryStatus.CLOSED) {
            throw new BusinessRuleException("This enquiry is closed. Reopen it before admitting");
        }

        StudentDetail admitted = studentService.admit(request);
        Student student = students.findByUuid(admitted.id())
                .orElseThrow(() -> ResourceNotFoundException.of("Student", admitted.id()));
        enquiry.admitted(student);
        log.info("Enquiry {} admitted as student {}", enquiry.getId(), student.getId());
        return admitted;
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private Enquiry find(UUID id) {
        return enquiries.findByUuid(id).orElseThrow(() -> ResourceNotFoundException.of("Enquiry", id));
    }

    private void apply(Enquiry enquiry, EnquiryRequest request) {
        enquiry.describeChild(request.childFirstName().trim(), request.childLastName().trim(),
                request.dateOfBirth(), request.gender(), resolveClass(request.classId()));
        enquiry.describeParent(request.parentFirstName().trim(), request.parentLastName().trim(),
                request.relationship(), request.phone().trim(), blankToNull(request.email()));
        enquiry.setNotes(blankToNull(request.notes()));
    }

    private SchoolClass resolveClass(UUID classId) {
        if (classId == null) {
            return null;
        }
        SchoolClass schoolClass = classes.findByUuid(classId)
                .orElseThrow(() -> ResourceNotFoundException.of("Class", classId));
        if (schoolClass.isDeleted()) {
            throw ResourceNotFoundException.of("Class", classId);
        }
        return schoolClass;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String label(EnquiryStatus status) {
        return switch (status) {
            case NEW -> "New";
            case CONTACTED -> "Contacted";
            case VISIT_BOOKED -> "Visit booked";
            case ADMITTED -> "Admitted";
            case CLOSED -> "Closed";
        };
    }

    private EnquiryResponse toResponse(Enquiry e) {
        SchoolClass schoolClass = e.getSchoolClass();
        Student student = e.getStudent();
        return new EnquiryResponse(
                e.getUuid(), e.getEnquiryNumber(), e.getStatus(), e.getSource(),
                e.getChildFirstName(), e.getChildLastName(), e.getDateOfBirth(), e.getGender(),
                schoolClass == null ? null : schoolClass.getUuid(),
                schoolClass == null ? null : schoolClass.getName(),
                e.getParentFirstName(), e.getParentLastName(), e.getRelationship(), e.getPhone(), e.getEmail(),
                e.getNotes(), e.getVisitOn(), e.getVisitTime(), e.getClosedReason(),
                student == null ? null : student.getUuid(),
                student == null ? null : student.getAdmissionNumber(),
                e.getCreatedAt(), e.getStatusChangedAt());
    }
}
