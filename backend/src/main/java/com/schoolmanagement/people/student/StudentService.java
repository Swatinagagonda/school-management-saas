package com.schoolmanagement.people.student;

import com.schoolmanagement.people.enrollment.dto.EnrollmentRequest;
import com.schoolmanagement.people.enrollment.EnrollmentService;
import com.schoolmanagement.people.enrollment.EnrollmentRepository;
import com.schoolmanagement.people.enrollment.Enrollment;
import com.schoolmanagement.people.enrollment.EnrollmentStatus;
import com.schoolmanagement.common.storage.ImageType;
import com.schoolmanagement.common.storage.FileStorage;
import com.schoolmanagement.common.storage.ImagePreparer;
import com.schoolmanagement.common.storage.StoredFiles;
import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.common.error.ApiException;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ErrorCode;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.numbering.NumberSequenceService;
import com.schoolmanagement.people.enrollment.ClassScope;
import com.schoolmanagement.people.guardian.Guardian;
import com.schoolmanagement.people.guardian.GuardianKeys;
import com.schoolmanagement.people.guardian.GuardianRepository;
import com.schoolmanagement.people.guardian.StudentGuardian;
import com.schoolmanagement.people.guardian.StudentGuardianRepository;
import com.schoolmanagement.people.guardian.dto.GuardianMatch;
import com.schoolmanagement.people.guardian.dto.GuardianRequest;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.people.student.dto.StudentRequest;
import com.schoolmanagement.people.student.dto.StudentSummary;
import com.schoolmanagement.people.student.dto.UpdateStudentStatusRequest;
import com.schoolmanagement.platform.campus.Campus;
import com.schoolmanagement.platform.campus.CampusRepository;
import com.schoolmanagement.platform.plan.Plan;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Student management for the caller's school.
 *
 * <p>No method takes a school id and none checks ownership: the repository is
 * tenant-filtered by Hibernate and the rows are protected by a PostgreSQL
 * policy. A student belonging to another school is not found, so a foreign id
 * yields 404 rather than 403 -- a 403 would confirm the record exists.
 */
@Service
public class StudentService {

    private static final Logger log = LoggerFactory.getLogger(StudentService.class);

    private final StudentRepository studentRepository;
    private final GuardianRepository guardianRepository;
    private final StudentGuardianRepository studentGuardianRepository;
    private final CampusRepository campusRepository;
    private final SchoolRepository schoolRepository;
    private final NumberSequenceService numberSequenceService;
    private final StudentMapper mapper;
    private final EnrollmentService enrollmentService;
    private final EnrollmentRepository enrollmentRepository;
    private final FileStorage fileStorage;
    private final StoredFiles storedFiles;
    private final SchoolClock clock;

    public StudentService(StudentRepository studentRepository,
                          GuardianRepository guardianRepository,
                          StudentGuardianRepository studentGuardianRepository,
                          CampusRepository campusRepository,
                          SchoolRepository schoolRepository,
                          NumberSequenceService numberSequenceService,
                          StudentMapper mapper,
                          EnrollmentService enrollmentService,
                          EnrollmentRepository enrollmentRepository,
                          FileStorage fileStorage,
                          StoredFiles storedFiles,
                          SchoolClock clock) {
        this.studentRepository = studentRepository;
        this.guardianRepository = guardianRepository;
        this.studentGuardianRepository = studentGuardianRepository;
        this.campusRepository = campusRepository;
        this.schoolRepository = schoolRepository;
        this.numberSequenceService = numberSequenceService;
        this.mapper = mapper;
        this.enrollmentService = enrollmentService;
        this.enrollmentRepository = enrollmentRepository;
        this.fileStorage = fileStorage;
        this.storedFiles = storedFiles;
        this.clock = clock;
    }

    // =====================================================================
    // Read
    // =====================================================================

    @Transactional(readOnly = true)
    public PageResponse<StudentSummary> search(String search,
                                               StudentStatus status,
                                               Gender gender,
                                               UUID campusId,
                                               Pageable pageable) {
        return searchIn(search, status, gender, new ClassScope(campusId, null, null), pageable);
    }

    /** As above, narrowed to a campus, class and/or section (current enrolment). */
    @Transactional(readOnly = true)
    public PageResponse<StudentSummary> searchIn(String search,
                                                 StudentStatus status,
                                                 Gender gender,
                                                 ClassScope scope,
                                               Pageable pageable) {
        return searchIn(search, status, gender, scope, pageable, null);
    }

    /**
     * As above; with {@code byClass} set, ordered by current class and section
     * (see {@link StudentSpecifications#orderedByClass}) and {@code pageable}'s
     * own sort ignored.
     */
    @Transactional(readOnly = true)
    public PageResponse<StudentSummary> searchIn(String search,
                                                 StudentStatus status,
                                                 Gender gender,
                                                 ClassScope scope,
                                                 Pageable pageable,
                                                 org.springframework.data.domain.Sort.Direction byClass) {
        return searchIn(search, status, gender, scope, pageable, byClass, false);
    }

    /** As above; with {@code unplaced}, only students in no section this session. */
    @Transactional(readOnly = true)
    public PageResponse<StudentSummary> searchIn(String search,
                                                 StudentStatus status,
                                                 Gender gender,
                                                 ClassScope scope,
                                                 Pageable pageable,
                                                 org.springframework.data.domain.Sort.Direction byClass,
                                                 boolean unplaced) {
        return searchIn(search, status, gender, scope, pageable, byClass, unplaced, null);
    }

    /** As above; with {@code also}, one more filter, such as former students who left in a year. */
    @Transactional(readOnly = true)
    public PageResponse<StudentSummary> searchIn(String search,
                                                 StudentStatus status,
                                                 Gender gender,
                                                 ClassScope scope,
                                                 Pageable pageable,
                                                 org.springframework.data.domain.Sort.Direction byClass,
                                                 boolean unplaced,
                                                 org.springframework.data.jpa.domain.Specification<Student> also) {
        var spec = StudentSpecifications.filter(search, status, gender, scope);
        if (unplaced) {
            spec = spec.and(StudentSpecifications.notPlaced());
        }
        if (also != null) {
            spec = spec.and(also);
        }
        if (byClass != null) {
            spec = spec.and(StudentSpecifications.orderedByClass(byClass));
            pageable = org.springframework.data.domain.PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        }
        Page<Student> page = studentRepository.findAll(spec, pageable);

        // Guardians for the whole page in ONE query, then grouped in memory.
        // Asking per student would be 20 extra queries on the most-visited
        // screen in the product.
        List<Long> studentIds = page.getContent().stream().map(Student::getId).toList();
        var guardiansByStudent = loadGuardiansFor(studentIds);
        // Class and section the same way: one query for the page, not one per row.
        Map<Long, Enrollment> placement = studentIds.isEmpty() ? Map.of()
                : enrollmentRepository.findCurrentForStudents(studentIds).stream()
                        .collect(java.util.stream.Collectors.toMap(
                                e -> e.getStudent().getId(), e -> e, (a, b) -> a));

        return PageResponse.from(page, student -> {
            List<StudentGuardian> links =
                    guardiansByStudent.getOrDefault(student.getId(), List.of());
            Enrollment now = placement.get(student.getId());
            return mapper.toSummary(student,
                    mapper.primaryGuardianName(links),
                    mapper.primaryGuardianPhone(links),
                    mapper.primaryGuardianRelationship(links),
                    now == null ? null : now.getSchoolClass().getName(),
                    now == null ? null : now.getSection().getName());
        });
    }

    @Transactional(readOnly = true)
    public StudentDetail get(UUID id) {
        Student student = find(id);
        List<StudentGuardian> links = studentGuardianRepository.findByStudentId(student.getId());
        return mapper.toDetail(student, mapper.toGuardianResponses(links));
    }

    // =====================================================================
    // Write
    // =====================================================================

    @Transactional
    public StudentDetail admit(StudentRequest request) {
        enforcePlanStudentLimit();
        validateDates(request);

        School school = currentSchool();
        String prefix = school.getSettings().admissionNumberPrefix();
        String admissionNumber = numberSequenceService.next(NumberSequenceService.ADMISSION, prefix);

        Student student = new Student(
                admissionNumber, request.firstName(), request.lastName(),
                request.dateOfBirth(), request.gender(), request.admissionDate());

        applyOptionalFields(student, request);
        student.setCampus(resolveCampus(request.campusId()));

        Student saved = studentRepository.save(student);

        List<StudentGuardian> links = attachGuardians(saved, request.guardians());

        // Admit and place in one step. Same transaction: if the section is
        // full, the admission is refused too, rather than leaving a student
        // admitted but in no class.
        if (request.sectionId() != null) {
            enrollmentService.enrol(new EnrollmentRequest(
                    saved.getUuid(), request.sectionId(), request.rollNumber(), null));
        }

        log.info("Admitted student {} ({})", saved.getId(), admissionNumber);
        return mapper.toDetail(saved, mapper.toGuardianResponses(links));
    }

    // =====================================================================
    // Photo
    // =====================================================================

    /** A photo's bytes and the type they were checked to be. */
    public record Photo(byte[] content, String contentType) {
    }

    @Transactional
    public StudentDetail uploadPhoto(UUID id, byte[] content) {
        // Re-saved, so no camera metadata (a GPS position) is kept: a child's
        // photo taken at home must not say where the child lives.
        ImagePreparer.Prepared photo = ImagePreparer.prepare(content, ImagePreparer.Use.PHOTO, "photo");
        Student student = find(id);
        String previous = student.getPhotoUrl();

        String key = fileStorage.store(TenantContext.require(), "photos", photo.type().extension(), photo.content());
        student.setPhotoUrl(key);
        Student saved = studentRepository.save(student);
        storedFiles.replaced(TenantContext.require(), key, previous);
        return mapper.toDetail(saved, mapper.toGuardianResponses(
                studentGuardianRepository.findByStudentId(saved.getId())));
    }

    /** The photo, or empty. Another school's student is not found, so neither is their photo. */
    @Transactional(readOnly = true)
    public java.util.Optional<Photo> photo(UUID id) {
        Student student = find(id);
        String key = student.getPhotoUrl();
        if (key == null) {
            return java.util.Optional.empty();
        }
        return fileStorage.read(TenantContext.require(), key)
                .flatMap(bytes -> ImageType.fromKey(key).map(t -> new Photo(bytes, t.contentType())));
    }

    @Transactional
    public StudentDetail removePhoto(UUID id) {
        Student student = find(id);
        String key = student.getPhotoUrl();
        student.setPhotoUrl(null);
        Student saved = studentRepository.save(student);
        storedFiles.removed(TenantContext.require(), key);
        return mapper.toDetail(saved, mapper.toGuardianResponses(
                studentGuardianRepository.findByStudentId(saved.getId())));
    }

    @Transactional
    public StudentDetail update(UUID id, StudentRequest request) {
        validateDates(request);
        Student student = find(id);

        student.setFirstName(request.firstName());
        student.setLastName(request.lastName());
        student.setDateOfBirth(request.dateOfBirth());
        student.setGender(request.gender());
        student.setAdmissionDate(request.admissionDate());
        applyOptionalFields(student, request);

        if (request.campusId() != null) {
            student.setCampus(resolveCampus(request.campusId()));
        }

        Student saved = studentRepository.save(student);
        List<StudentGuardian> links = studentGuardianRepository.findByStudentId(saved.getId());
        return mapper.toDetail(saved, mapper.toGuardianResponses(links));
    }

    /**
     * Changes a student's status. Marking one as left (Withdrawn, Transferred or Passed out) records the day
     * and reason (owner, 2026-11-06); nothing is deleted. Withdrawn and Transferred also end this year's place
     * in their class, as Withdraw on the class list does, so they leave the class list and its seats. Passed
     * out keeps this year's place, so their final results and marksheets stay with the class. Coming back
     * clears the day and reason; they are placed in a class again from the class list.
     */
    @Transactional
    public StudentDetail changeStatus(UUID id, UpdateStudentStatusRequest request) {
        Student student = find(id);
        StudentStatus previous = student.getStatus();

        student.setStatus(request.status());
        if (request.status().hasLeft()) {
            student.setLeft(request.leftOn() != null ? request.leftOn() : clock.today(), request.reason());
            if (request.status() != StudentStatus.GRADUATED) {
                for (Enrollment current : enrollmentRepository.findCurrentForStudents(List.of(student.getId()))) {
                    current.setStatus(EnrollmentStatus.WITHDRAWN);
                    enrollmentRepository.save(current);
                }
            }
        } else if (previous.hasLeft()) {
            student.setLeft(null, null);
        }
        Student saved = studentRepository.save(student);

        log.info("Student {} status changed from {} to {}{}",
                saved.getId(), previous, request.status(),
                request.reason() == null ? "" : " (" + request.reason() + ")");

        List<StudentGuardian> links = studentGuardianRepository.findByStudentId(saved.getId());
        return mapper.toDetail(saved, mapper.toGuardianResponses(links));
    }

    /**
     * Soft-deletes a student.
     *
     * <p>Never a hard delete. A student accumulates attendance, invoices and
     * results; removing the row would either cascade those away or fail on a
     * foreign key, and either outcome is worse than an archived record. The
     * row stays and drops out of every list via a partial index.
     */
    @Transactional
    public void delete(UUID id) {
        Student student = find(id);

        if (student.isDeleted()) {
            return;
        }
        // Only a record made by mistake may be archived; a real student is marked as left instead.
        if (studentRepository.hasFeeBills(student.getId()) || studentRepository.hasMarks(student.getId())
                || studentRepository.hasAttendance(student.getId())) {
            throw new BusinessRuleException(
                    "%s has fee bills, marks or attendance, so their record is kept. Mark them as Withdrawn, Transferred or Passed out instead."
                            .formatted(student.fullName()));
        }

        student.markDeleted();
        studentRepository.save(student);
        log.info("Student {} archived", student.getId());
    }

    // =====================================================================
    // Guardians
    // =====================================================================

    /**
     * Parents already on file who match a phone number being typed in.
     *
     * <p>Only suggestions: the clerk decides whether it is the same person,
     * and links them by sending the id back in the admission request.
     */
    @Transactional(readOnly = true)
    public List<GuardianMatch> findGuardianMatches(String phone) {
        String phoneKey = GuardianKeys.phoneKey(phone);
        if (phoneKey == null) {
            return List.of();
        }

        List<Guardian> guardians = guardianRepository.findMatches(TenantContext.require(), phoneKey);
        if (guardians.isEmpty()) {
            return List.of();
        }

        Map<Long, List<GuardianMatch.Child>> children = new LinkedHashMap<>();
        for (StudentGuardian link : studentGuardianRepository.findAllByGuardianIdIn(
                guardians.stream().map(Guardian::getId).toList())) {
            Student child = link.getStudent();
            children.computeIfAbsent(link.getGuardian().getId(), k -> new ArrayList<>())
                    .add(new GuardianMatch.Child(child.getUuid(), child.fullName(), child.getAdmissionNumber()));
        }

        return guardians.stream()
                .map(g -> new GuardianMatch(g.getUuid(), g.getFirstName(), g.getLastName(), g.fullName(),
                        g.getPhone(), children.getOrDefault(g.getId(), List.of())))
                .toList();
    }

    @Transactional
    public StudentDetail addGuardian(UUID studentId, GuardianRequest request) {
        Student student = find(studentId);
        attachGuardians(student, List.of(request));

        List<StudentGuardian> links = studentGuardianRepository.findByStudentId(student.getId());
        return mapper.toDetail(student, mapper.toGuardianResponses(links));
    }

    @Transactional
    public StudentDetail removeGuardian(UUID studentId, UUID guardianId) {
        Student student = find(studentId);
        Guardian guardian = guardianRepository.findByUuid(guardianId)
                .orElseThrow(() -> ResourceNotFoundException.of("Guardian", guardianId));

        StudentGuardian link = studentGuardianRepository
                .findByStudentIdAndGuardianId(student.getId(), guardian.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "That guardian is not linked to this student"));

        studentGuardianRepository.delete(link);
        studentGuardianRepository.flush();

        // The guardian record itself survives if other children reference it.
        // Removing it would break a sibling's contact details.
        if (studentGuardianRepository.countByGuardianId(guardian.getId()) == 0) {
            guardian.markDeleted();
            guardianRepository.save(guardian);
        }

        List<StudentGuardian> links = studentGuardianRepository.findByStudentId(student.getId());
        return mapper.toDetail(student, mapper.toGuardianResponses(links));
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private Student find(UUID id) {
        return studentRepository.findByUuid(id)
                .filter(student -> !student.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Student", id));
    }

    private School currentSchool() {
        Long schoolId = TenantContext.require();
        return schoolRepository.findById(schoolId)
                .orElseThrow(() -> ResourceNotFoundException.of("School", schoolId));
    }

    /**
     * Cross-field rules a DTO annotation cannot express.
     *
     * <p>{@code @Past} can check that a birth date is in the past, but only
     * the service can see both dates at once.
     */
    private void validateDates(StudentRequest request) {
        if (request.admissionDate().isBefore(request.dateOfBirth())) {
            throw new BusinessRuleException("Admission date cannot be before the date of birth");
        }
    }

    private void applyOptionalFields(Student student, StudentRequest request) {
        student.setBloodGroup(request.bloodGroup());
        student.setNationality(request.nationality());
        student.setReligion(request.religion());
        student.setPreviousSchool(request.previousSchool());
        // No photo here: it is uploaded on its own, so saving the form can
        // never change or remove it.
        student.setPhone(request.phone());
        student.setEmail(request.email());
        student.setAddress(request.address());
        student.setCity(request.city());
    }

    /**
     * Resolves the campus, defaulting to the school's primary one.
     *
     * <p>A foreign campus id simply is not found -- the repository is
     * tenant-filtered -- so this cannot be used to attach a student to another
     * school's campus.
     */
    private Campus resolveCampus(UUID campusId) {
        if (campusId == null) {
            return campusRepository.findByPrimaryTrue().orElse(null);
        }
        return campusRepository.findByUuid(campusId)
                .orElseThrow(() -> ResourceNotFoundException.of("Campus", campusId));
    }

    /**
     * Links guardians: an existing one when the request names it, else a new one.
     *
     * <p>Reuse matters -- a second record for a parent who already has a child
     * here would split the family fee report and mean a phone change had to be
     * made twice -- but it is the clerk's call, made on the admission screen
     * after the lookup shows who is on file. Matching silently on phone alone
     * would merge two families who happen to share a number.
     */
    private List<StudentGuardian> attachGuardians(Student student, List<GuardianRequest> requests) {
        if (requests == null || requests.isEmpty()) {
            return List.of();
        }

        List<StudentGuardian> created = new ArrayList<>();

        for (GuardianRequest request : requests) {
            // findByUuid is tenant-filtered: another school's guardian id is
            // simply not found.
            Guardian guardian = request.existingGuardianId() != null
                    ? guardianRepository.findByUuidAndDeletedAtIsNull(request.existingGuardianId())
                            .orElseThrow(() -> ResourceNotFoundException.of("Guardian", request.existingGuardianId()))
                    : guardianRepository.save(newGuardian(request));

            if (studentGuardianRepository
                    .findByStudentIdAndGuardianId(student.getId(), guardian.getId())
                    .isPresent()) {
                throw new BusinessRuleException(
                        "%s is already linked to this student".formatted(guardian.fullName()));
            }

            StudentGuardian link = new StudentGuardian(student, guardian, request.relationship());
            link.setEmergencyContact(request.emergencyContact());
            link.setCanPickup(request.canPickup());

            if (request.primary()) {
                demoteExistingPrimary(student);
                link.setPrimary(true);
            }

            created.add(studentGuardianRepository.save(link));
        }

        // If nothing was marked primary and the student has no primary yet,
        // promote the first. A student with no primary contact is unreachable,
        // which defeats the point of recording guardians at all.
        ensurePrimaryExists(student);

        return studentGuardianRepository.findByStudentId(student.getId());
    }

    private Guardian newGuardian(GuardianRequest request) {
        Guardian guardian = new Guardian(request.firstName(), request.lastName(), request.phone());
        guardian.setAlternatePhone(request.alternatePhone());
        guardian.setEmail(request.email());
        guardian.setOccupation(request.occupation());
        guardian.setAddress(request.address());
        return guardian;
    }

    /**
     * Demotes the current primary before another is promoted.
     *
     * <p>Flushed immediately: a partial unique index allows only one primary
     * per student, so promoting first would violate it mid-transaction.
     */
    private void demoteExistingPrimary(Student student) {
        studentGuardianRepository.findPrimaryForStudent(student.getId())
                .ifPresent(existing -> {
                    existing.setPrimary(false);
                    studentGuardianRepository.saveAndFlush(existing);
                });
    }

    private void ensurePrimaryExists(Student student) {
        if (studentGuardianRepository.findPrimaryForStudent(student.getId()).isPresent()) {
            return;
        }
        studentGuardianRepository.findByStudentId(student.getId()).stream()
                .findFirst()
                .ifPresent(first -> {
                    first.setPrimary(true);
                    studentGuardianRepository.save(first);
                });
    }

    /**
     * Refuses to exceed the student allowance of the school's plan.
     *
     * <p>402 rather than 403: the caller is permitted to admit students, their
     * subscription simply does not stretch that far. Only ACTIVE students
     * count, so archiving a leaver frees a place.
     */
    private void enforcePlanStudentLimit() {
        Plan plan = currentSchool().getPlan();

        if (plan.hasUnlimitedStudents()) {
            return;
        }

        long current = studentRepository.countByStatusAndDeletedAtIsNull(StudentStatus.ACTIVE);
        if (!plan.allowsStudentCount(current + 1)) {
            throw new PlanLimitExceededException(
                    "The %s plan allows %d students. Upgrade to admit more."
                            .formatted(plan.getName(), plan.getMaxStudents()));
        }
    }

    /** 402 Payment Required: a subscription limit, not a permission failure. */
    public static class PlanLimitExceededException extends ApiException {
        public PlanLimitExceededException(String message) {
            super(HttpStatus.PAYMENT_REQUIRED, ErrorCode.PLAN_LIMIT_EXCEEDED, message);
        }
    }

    /**
     * Guardians for a whole page of students in one query, grouped by student.
     *
     * <p>One query for the page rather than one per row. At 20 rows that is
     * the difference between 2 queries and 21.
     */
    private java.util.Map<Long, List<StudentGuardian>> loadGuardiansFor(List<Long> studentIds) {
        if (studentIds.isEmpty()) {
            return java.util.Map.of();
        }
        return studentGuardianRepository.findAllByStudentIdIn(studentIds).stream()
                .collect(java.util.stream.Collectors.groupingBy(
                        link -> link.getStudent().getId()));
    }
}
