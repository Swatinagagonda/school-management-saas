package com.schoolmanagement.people.admission;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.common.error.ApiException;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.people.admission.AdmissionSheetReader.SheetRow;
import com.schoolmanagement.people.admission.dto.BulkAdmissionDtos.Admitted;
import com.schoolmanagement.people.admission.dto.BulkAdmissionDtos.Match;
import com.schoolmanagement.people.admission.dto.BulkAdmissionDtos.Parent;
import com.schoolmanagement.people.admission.dto.BulkAdmissionDtos.Preview;
import com.schoolmanagement.people.admission.dto.BulkAdmissionDtos.Problem;
import com.schoolmanagement.people.admission.dto.BulkAdmissionDtos.Result;
import com.schoolmanagement.people.admission.dto.BulkAdmissionDtos.Row;
import com.schoolmanagement.people.enrollment.Enrollment;
import com.schoolmanagement.people.enrollment.EnrollmentRepository;
import com.schoolmanagement.people.guardian.GuardianKeys;
import com.schoolmanagement.people.guardian.Relationship;
import com.schoolmanagement.people.guardian.dto.GuardianMatch;
import com.schoolmanagement.people.guardian.dto.GuardianRequest;
import com.schoolmanagement.people.guardian.dto.GuardianResponse;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.StudentStatus;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.people.student.dto.StudentRequest;
import com.schoolmanagement.platform.plan.Plan;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.tenant.TenantContext;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Admitting a whole section from an Excel file (STEP 2B-b).
 *
 * <p>{@link #preview} reads the file and checks every row with the rules of a
 * single admission, saving nothing. {@link #importFile} checks it all again,
 * refuses unless it is the same file and has no problems left, and then
 * admits every row through {@link StudentService#admit} -- the plan limit,
 * the admission number, the parents and the enrolment exactly as one at a
 * time -- in one transaction: any row failing undoes them all (owner
 * decision: all or nothing).
 *
 * <p>Admission numbers come from the school's sequence, in row order (owner
 * decision). A parent already on file with the same phone number is linked
 * only where the clerk chose it in the preview (owner decision); children in
 * the file sharing a parent's phone number share one new parent. Portal
 * logins are not created here (owner decision).
 */
@Service
public class BulkAdmissionService {

    private static final Logger log = LoggerFactory.getLogger(BulkAdmissionService.class);
    private static final DateTimeFormatter SHOWN = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    private static final Map<String, AdmissionColumn> FIELD_COLUMNS = Map.ofEntries(
            Map.entry("firstName", AdmissionColumn.FIRST_NAME), Map.entry("lastName", AdmissionColumn.LAST_NAME),
            Map.entry("gender", AdmissionColumn.GENDER), Map.entry("dateOfBirth", AdmissionColumn.DATE_OF_BIRTH),
            Map.entry("rollNumber", AdmissionColumn.ROLL_NUMBER), Map.entry("bloodGroup", AdmissionColumn.BLOOD_GROUP),
            Map.entry("religion", AdmissionColumn.RELIGION), Map.entry("nationality", AdmissionColumn.NATIONALITY),
            Map.entry("previousSchool", AdmissionColumn.PREVIOUS_SCHOOL), Map.entry("address", AdmissionColumn.ADDRESS),
            Map.entry("city", AdmissionColumn.CITY), Map.entry("phone", AdmissionColumn.PHONE),
            Map.entry("email", AdmissionColumn.EMAIL),
            Map.entry("guardians[0].relationship", AdmissionColumn.PARENT1_RELATIONSHIP),
            Map.entry("guardians[0].firstName", AdmissionColumn.PARENT1_FIRST_NAME),
            Map.entry("guardians[0].lastName", AdmissionColumn.PARENT1_LAST_NAME),
            Map.entry("guardians[0].phone", AdmissionColumn.PARENT1_PHONE),
            Map.entry("guardians[0].email", AdmissionColumn.PARENT1_EMAIL),
            Map.entry("guardians[0].occupation", AdmissionColumn.PARENT1_OCCUPATION),
            Map.entry("guardians[1].relationship", AdmissionColumn.PARENT2_RELATIONSHIP),
            Map.entry("guardians[1].firstName", AdmissionColumn.PARENT2_FIRST_NAME),
            Map.entry("guardians[1].lastName", AdmissionColumn.PARENT2_LAST_NAME),
            Map.entry("guardians[1].phone", AdmissionColumn.PARENT2_PHONE),
            Map.entry("guardians[1].email", AdmissionColumn.PARENT2_EMAIL),
            Map.entry("guardians[1].occupation", AdmissionColumn.PARENT2_OCCUPATION));

    private final StudentService students;
    private final StudentRepository studentRepository;
    private final EnrollmentRepository enrollments;
    private final AcademicStructureService academics;
    private final SchoolRepository schools;
    private final SchoolClock clock;
    private final Validator validator;

    public BulkAdmissionService(StudentService students, StudentRepository studentRepository,
                                EnrollmentRepository enrollments, AcademicStructureService academics,
                                SchoolRepository schools, SchoolClock clock, Validator validator) {
        this.students = students;
        this.studentRepository = studentRepository;
        this.enrollments = enrollments;
        this.academics = academics;
        this.schools = schools;
        this.clock = clock;
        this.validator = validator;
    }

    /** The sample file, built from the same columns the reader reads. */
    public byte[] sample() {
        return AdmissionSample.build();
    }

    @Transactional(readOnly = true)
    public Preview preview(UUID sectionId, LocalDate admissionDate, byte[] file) {
        return check(sectionId, admissionDate, file).preview();
    }

    /**
     * Admits every row of the previewed file.
     *
     * @param links a parent in the file (by {@link Parent#key()}) to the
     *              parent on file the clerk chose as the same person
     */
    @Transactional
    public Result importFile(UUID sectionId, LocalDate admissionDate, byte[] file, String fileHash,
                             Map<String, UUID> links) {
        Checked checked = check(sectionId, admissionDate, file);
        Preview preview = checked.preview();
        if (fileHash == null || !fileHash.equalsIgnoreCase(preview.fileHash())) {
            throw new BusinessRuleException("This is not the file that was previewed. Preview it again, then import.");
        }
        if (!preview.canImport()) {
            throw new BusinessRuleException("The file still has problems. Preview it again and fix them first.");
        }
        Map<String, Set<UUID>> allowed = preview.parents().stream().collect(Collectors.toMap(Parent::key,
                p -> p.matches().stream().map(Match::guardianId).collect(Collectors.toSet())));
        links.forEach((key, guardianId) -> {
            if (!allowed.getOrDefault(key, Set.of()).contains(guardianId)) {
                throw new BusinessRuleException(
                        "A parent chosen as the same person is not one of the matches shown. Preview the file again.");
            }
        });

        Map<String, UUID> created = new HashMap<>();
        List<Admitted> admitted = new ArrayList<>();
        for (int i = 0; i < checked.rows().size(); i++) {
            SheetRow row = checked.rows().get(i);
            StudentRequest request = request(row, checked.admissionDate(), checked.sectionId(), key -> {
                UUID existing = links.get(key);
                return existing != null ? existing : created.get(key);
            });
            StudentDetail detail;
            try {
                detail = students.admit(request);
            } catch (ApiException refused) {
                throw new BusinessRuleException("Row %d: %s Nothing was saved.".formatted(row.rowNumber(), refused.getMessage()));
            }
            for (GuardianResponse guardian : detail.guardians()) {
                String key = GuardianKeys.phoneKey(guardian.phone());
                if (key != null) {
                    created.putIfAbsent(key, guardian.id());
                }
            }
            admitted.add(new Admitted(row.rowNumber(), detail.id(), detail.fullName(),
                    detail.admissionNumber()));
        }
        log.info("Admitted {} students from a file into section {}", admitted.size(), checked.sectionId());
        return new Result(checked.sectionId(), preview.sectionName(), admitted.size(), admitted);
    }

    // ------------------------------------------------------------ checking

    private record Checked(Preview preview, List<SheetRow> rows, UUID sectionId, LocalDate admissionDate) {
    }

    private Checked check(UUID sectionId, LocalDate admissionDate, byte[] file) {
        LocalDate today = clock.today();
        LocalDate admittedOn = admissionDate == null ? today : admissionDate;
        if (admittedOn.isAfter(today)) {
            throw new BusinessRuleException("The admission date cannot be in the future");
        }
        var session = academics.requireCurrentSession();
        Section section = academics.findSection(sectionId);
        AdmissionSheetReader.Sheet sheet = AdmissionSheetReader.read(file);
        List<SheetRow> rows = sheet.rows();

        Map<Integer, List<Problem>> errors = new LinkedHashMap<>();
        Map<Integer, List<Problem>> warnings = new LinkedHashMap<>();
        rows.forEach(r -> {
            errors.put(r.rowNumber(), new ArrayList<>());
            warnings.put(r.rowNumber(), new ArrayList<>());
        });

        for (SheetRow row : rows) {
            checkRow(row, admittedOn, sectionId, errors.get(row.rowNumber()));
        }
        checkRollNumbers(rows, section, session.getId(), errors);
        List<Parent> parents = checkParents(rows, errors);
        checkLookAlikes(rows, warnings);

        List<String> fileProblems = new ArrayList<>();
        if (rows.isEmpty()) {
            fileProblems.add("The file has no students under the header row.");
        }
        Plan plan = schools.findById(TenantContext.require()).orElseThrow().getPlan();
        long active = studentRepository.countByStatusAndDeletedAtIsNull(StudentStatus.ACTIVE);
        if (!plan.hasUnlimitedStudents() && !plan.allowsStudentCount(active + rows.size())) {
            fileProblems.add("The %s plan allows %d students. The school has %d, so it can admit %d more, and the file has %d."
                    .formatted(plan.getName(), plan.getMaxStudents(), active,
                            Math.max(plan.getMaxStudents() - active, 0), rows.size()));
        }
        long occupied = enrollments.countOccupiedSeats(section.getId(), session.getId());
        if (section.getCapacity() != null && occupied + rows.size() > section.getCapacity()) {
            fileProblems.add("%s has room for %d more (%d of %d taken), and the file has %d students. Increase its capacity or split the file."
                    .formatted(section.displayName(), Math.max(section.getCapacity() - occupied, 0), occupied,
                            section.getCapacity(), rows.size()));
        }

        int errorCount = errors.values().stream().mapToInt(List::size).sum();
        int warningCount = warnings.values().stream().mapToInt(List::size).sum();
        List<Row> shown = rows.stream().map(r -> shown(r, errors.get(r.rowNumber()), warnings.get(r.rowNumber()))).toList();
        Preview preview = new Preview(hash(file), section.displayName(), rows.size(), fileProblems,
                sheet.ignoredHeaders(), shown, parents, errorCount, warningCount,
                fileProblems.isEmpty() && errorCount == 0);
        return new Checked(preview, rows, sectionId, admittedOn);
    }

    /** One row on its own: what the reader could not read, then the rules of a single admission. */
    private void checkRow(SheetRow row, LocalDate admittedOn, UUID sectionId, List<Problem> errors) {
        row.problems().forEach((column, message) -> errors.add(new Problem(column.header(), message)));

        boolean parent2Given = AdmissionColumn.PARENT2_NEEDED.stream()
                .anyMatch(c -> row.get(c) != null || row.problems().containsKey(c))
                || row.get(AdmissionColumn.PARENT2_EMAIL) != null || row.get(AdmissionColumn.PARENT2_OCCUPATION) != null;
        if (parent2Given) {
            for (AdmissionColumn needed : AdmissionColumn.PARENT2_NEEDED) {
                if (row.get(needed) == null && !row.problems().containsKey(needed)) {
                    errors.add(new Problem(needed.header(), "Needed when Parent 2 is given"));
                }
            }
        }
        for (AdmissionColumn column : AdmissionColumn.values()) {
            if (column.required() && row.get(column) == null && !row.problems().containsKey(column)) {
                errors.add(new Problem(column.header(), "Needed"));
            }
        }

        // The rules of a single admission, on what could be read.
        StudentRequest request = request(row, admittedOn, sectionId, key -> null);
        for (ConstraintViolation<StudentRequest> violation : validator.validate(request)) {
            AdmissionColumn column = FIELD_COLUMNS.get(violation.getPropertyPath().toString());
            if (column == null) {
                continue; // the admission date and section, which are the screen's, not the file's
            }
            if (row.problems().containsKey(column) || row.get(column) == null && (column.required()
                    || AdmissionColumn.PARENT2_NEEDED.contains(column))) {
                continue; // already said: not readable, or needed
            }
            errors.add(new Problem(column.header(), message(violation)));
        }

        LocalDate born = date(row.get(AdmissionColumn.DATE_OF_BIRTH));
        if (born != null && born.isAfter(admittedOn) && !born.isAfter(clock.today())) {
            errors.add(new Problem(AdmissionColumn.DATE_OF_BIRTH.header(),
                    "Born after the admission date (%s)".formatted(admittedOn.format(SHOWN))));
        }
        String phone1 = GuardianKeys.phoneKey(row.get(AdmissionColumn.PARENT1_PHONE));
        if (phone1 != null && phone1.equals(GuardianKeys.phoneKey(row.get(AdmissionColumn.PARENT2_PHONE)))) {
            errors.add(new Problem(AdmissionColumn.PARENT2_PHONE.header(), "The same phone number as Parent 1"));
        }
        if (isTheExample(row)) {
            errors.add(new Problem(null, "This is the sample file's example row. Delete it."));
        }
    }

    private static boolean isTheExample(SheetRow row) {
        return "asha".equalsIgnoreCase(row.get(AdmissionColumn.FIRST_NAME))
                && "rao".equalsIgnoreCase(row.get(AdmissionColumn.LAST_NAME))
                && "2015-06-15".equals(row.get(AdmissionColumn.DATE_OF_BIRTH))
                && "9845012345".equals(GuardianKeys.phoneKey(row.get(AdmissionColumn.PARENT1_PHONE)));
    }

    private void checkRollNumbers(List<SheetRow> rows, Section section, Long sessionId, Map<Integer, List<Problem>> errors) {
        Set<String> taken = enrollments.findEnrolledInSection(section.getId(), sessionId).stream()
                .map(Enrollment::getRollNumber).filter(r -> r != null && !r.isBlank())
                .map(r -> r.trim().toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
        Map<String, List<Integer>> inFile = new LinkedHashMap<>();
        for (SheetRow row : rows) {
            String roll = row.get(AdmissionColumn.ROLL_NUMBER);
            if (roll == null) {
                continue;
            }
            String key = roll.trim().toLowerCase(Locale.ROOT);
            if (taken.contains(key)) {
                errors.get(row.rowNumber()).add(new Problem(AdmissionColumn.ROLL_NUMBER.header(),
                        "Roll no. %s is already taken in %s".formatted(roll, section.displayName())));
            }
            inFile.computeIfAbsent(key, k -> new ArrayList<>()).add(row.rowNumber());
        }
        inFile.forEach((roll, at) -> {
            if (at.size() > 1) {
                for (int rowNumber : at) {
                    errors.get(rowNumber).add(new Problem(AdmissionColumn.ROLL_NUMBER.header(),
                            "The same roll no. is on rows %s".formatted(join(at))));
                }
            }
        });
    }

    /**
     * Each parent in the file once, by phone number. One phone number is one
     * parent: two different names for it is a mistake to fix, not two people.
     */
    private List<Parent> checkParents(List<SheetRow> rows, Map<Integer, List<Problem>> errors) {
        record Seen(String name, String phone, int firstRow, List<Integer> rows) {
        }
        Map<String, Seen> parents = new LinkedHashMap<>();
        for (SheetRow row : rows) {
            for (ParentColumns p : ParentColumns.BOTH) {
                String phone = row.get(p.phone());
                String key = GuardianKeys.phoneKey(phone);
                if (key == null || row.get(p.firstName()) == null || row.get(p.lastName()) == null) {
                    continue;
                }
                String name = row.get(p.firstName()) + " " + row.get(p.lastName());
                Seen seen = parents.get(key);
                if (seen == null) {
                    parents.put(key, new Seen(name, phone, row.rowNumber(), new ArrayList<>(List.of(row.rowNumber()))));
                } else if (!seen.name().equalsIgnoreCase(name)) {
                    errors.get(row.rowNumber()).add(new Problem(p.phone().header(),
                            "Row %d gives this phone number for %s. One phone number is one parent: use the same name, or check the number."
                                    .formatted(seen.firstRow(), seen.name())));
                } else if (!seen.rows().contains(row.rowNumber())) {
                    seen.rows().add(row.rowNumber());
                }
            }
        }
        List<Parent> result = new ArrayList<>();
        parents.forEach((key, seen) -> {
            List<Match> matches = students.findGuardianMatches(seen.phone()).stream()
                    .map(m -> match(m, seen.name())).toList();
            result.add(new Parent(key, seen.name(), seen.phone(), seen.rows(), matches));
        });
        return result;
    }

    private static Match match(GuardianMatch m, String nameInFile) {
        return new Match(m.id(), m.fullName(), m.phone(),
                m.children().stream().map(c -> "%s (%s)".formatted(c.fullName(), c.admissionNumber())).toList(),
                m.fullName().strip().equalsIgnoreCase(nameInFile.strip()));
    }

    /** The same child twice in the file, or a child already in the school: a warning, not a stop. */
    private void checkLookAlikes(List<SheetRow> rows, Map<Integer, List<Problem>> warnings) {
        Map<String, List<Integer>> inFile = new LinkedHashMap<>();
        Set<LocalDate> births = new java.util.HashSet<>();
        for (SheetRow row : rows) {
            String key = lookAlike(row.get(AdmissionColumn.FIRST_NAME), row.get(AdmissionColumn.LAST_NAME),
                    date(row.get(AdmissionColumn.DATE_OF_BIRTH)));
            if (key != null) {
                inFile.computeIfAbsent(key, k -> new ArrayList<>()).add(row.rowNumber());
                births.add(date(row.get(AdmissionColumn.DATE_OF_BIRTH)));
            }
        }
        inFile.forEach((key, at) -> {
            if (at.size() > 1) {
                at.forEach(r -> warnings.get(r).add(new Problem(null,
                        "Rows %s look like the same child (same name and date of birth)".formatted(join(at)))));
            }
        });
        if (births.isEmpty()) {
            return;
        }
        Map<String, List<Student>> onFile = studentRepository.findByDateOfBirthInAndDeletedAtIsNull(births).stream()
                .collect(Collectors.groupingBy(s -> lookAlike(s.getFirstName(), s.getLastName(), s.getDateOfBirth())));
        inFile.forEach((key, at) -> {
            List<Student> same = onFile.getOrDefault(key, List.of());
            if (!same.isEmpty()) {
                String who = same.stream().map(s -> "%s (%s)".formatted(s.fullName(), s.getAdmissionNumber()))
                        .collect(Collectors.joining(", "));
                at.forEach(r -> warnings.get(r).add(new Problem(null,
                        "Already in the school with the same name and date of birth: %s".formatted(who))));
            }
        });
    }

    private static String lookAlike(String first, String last, LocalDate born) {
        if (first == null || last == null || born == null) {
            return null;
        }
        return first.strip().toLowerCase(Locale.ROOT) + "|" + last.strip().toLowerCase(Locale.ROOT) + "|" + born;
    }

    // ---------------------------------------------------------- the request

    /** Which columns are one parent's. */
    private record ParentColumns(AdmissionColumn relationship, AdmissionColumn firstName, AdmissionColumn lastName,
                                 AdmissionColumn phone, AdmissionColumn email, AdmissionColumn occupation,
                                 boolean first) {
        static final List<ParentColumns> BOTH = List.of(
                new ParentColumns(AdmissionColumn.PARENT1_RELATIONSHIP, AdmissionColumn.PARENT1_FIRST_NAME,
                        AdmissionColumn.PARENT1_LAST_NAME, AdmissionColumn.PARENT1_PHONE, AdmissionColumn.PARENT1_EMAIL,
                        AdmissionColumn.PARENT1_OCCUPATION, true),
                new ParentColumns(AdmissionColumn.PARENT2_RELATIONSHIP, AdmissionColumn.PARENT2_FIRST_NAME,
                        AdmissionColumn.PARENT2_LAST_NAME, AdmissionColumn.PARENT2_PHONE, AdmissionColumn.PARENT2_EMAIL,
                        AdmissionColumn.PARENT2_OCCUPATION, false));

        boolean given(SheetRow row) {
            return row.get(firstName) != null || row.get(lastName) != null || row.get(phone) != null
                    || row.get(relationship) != null;
        }
    }

    /**
     * The single admission this row is. Parent 1 is the primary contact, for
     * emergencies and pick-up, as on the admission form; Parent 2 may pick up.
     */
    private static StudentRequest request(SheetRow row, LocalDate admittedOn, UUID sectionId,
                                          java.util.function.Function<String, UUID> existingParent) {
        List<GuardianRequest> guardians = new ArrayList<>();
        for (ParentColumns p : ParentColumns.BOTH) {
            if (!p.first() && !p.given(row)) {
                continue;
            }
            String relationship = row.get(p.relationship());
            guardians.add(new GuardianRequest(row.get(p.firstName()), row.get(p.lastName()), row.get(p.phone()),
                    null, row.get(p.email()), row.get(p.occupation()), null,
                    relationship == null ? null : Relationship.valueOf(relationship),
                    p.first(), p.first(), true,
                    existingParent.apply(GuardianKeys.phoneKey(row.get(p.phone())))));
        }
        String gender = row.get(AdmissionColumn.GENDER);
        return new StudentRequest(row.get(AdmissionColumn.FIRST_NAME), row.get(AdmissionColumn.LAST_NAME),
                date(row.get(AdmissionColumn.DATE_OF_BIRTH)), gender == null ? null : Gender.valueOf(gender),
                admittedOn, null, row.get(AdmissionColumn.BLOOD_GROUP), row.get(AdmissionColumn.NATIONALITY),
                row.get(AdmissionColumn.RELIGION), row.get(AdmissionColumn.PREVIOUS_SCHOOL),
                row.get(AdmissionColumn.PHONE), row.get(AdmissionColumn.EMAIL), row.get(AdmissionColumn.ADDRESS),
                row.get(AdmissionColumn.CITY), guardians, sectionId, row.get(AdmissionColumn.ROLL_NUMBER));
    }

    // ------------------------------------------------------------- helpers

    private static Row shown(SheetRow row, List<Problem> errors, List<Problem> warnings) {
        LocalDate born = date(row.get(AdmissionColumn.DATE_OF_BIRTH));
        String gender = row.get(AdmissionColumn.GENDER);
        return new Row(row.rowNumber(), name(row.get(AdmissionColumn.FIRST_NAME), row.get(AdmissionColumn.LAST_NAME)),
                gender == null ? null : gender.charAt(0) + gender.substring(1).toLowerCase(Locale.ROOT),
                born == null ? null : born.format(SHOWN), row.get(AdmissionColumn.ROLL_NUMBER),
                name(row.get(AdmissionColumn.PARENT1_FIRST_NAME), row.get(AdmissionColumn.PARENT1_LAST_NAME)),
                name(row.get(AdmissionColumn.PARENT2_FIRST_NAME), row.get(AdmissionColumn.PARENT2_LAST_NAME)),
                errors, warnings);
    }

    private static String name(String first, String last) {
        String name = ((first == null ? "" : first) + " " + (last == null ? "" : last)).strip();
        return name.isEmpty() ? null : name;
    }

    private static LocalDate date(String iso) {
        return iso == null ? null : LocalDate.parse(iso);
    }

    private static String join(List<Integer> rows) {
        return rows.stream().map(String::valueOf).collect(Collectors.joining(", "));
    }

    private static String message(ConstraintViolation<?> violation) {
        Object max = violation.getConstraintDescriptor().getAttributes().get("max");
        if (violation.getConstraintDescriptor().getAnnotation() instanceof jakarta.validation.constraints.Size && max != null) {
            return "Too long: at most %s characters".formatted(max);
        }
        return violation.getMessage();
    }

    static String hash(byte[] file) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(file));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
