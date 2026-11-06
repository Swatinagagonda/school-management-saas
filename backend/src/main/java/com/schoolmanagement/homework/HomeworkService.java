package com.schoolmanagement.homework;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.academics.section.SectionRepository;
import com.schoolmanagement.academics.subject.Subject;
import com.schoolmanagement.academics.subject.SubjectRepository;
import com.schoolmanagement.attendance.AttendanceCalendarService;
import com.schoolmanagement.attendance.AttendanceSettings;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.storage.FileStorage;
import com.schoolmanagement.common.storage.ImageType;
import com.schoolmanagement.homework.dto.HomeworkDtos.FileContent;
import com.schoolmanagement.homework.dto.HomeworkDtos.FileRef;
import com.schoolmanagement.homework.dto.HomeworkDtos.HomeworkLists;
import com.schoolmanagement.homework.dto.HomeworkDtos.HomeworkRequest;
import com.schoolmanagement.homework.dto.HomeworkDtos.HomeworkResponse;
import com.schoolmanagement.homework.dto.HomeworkDtos.PostOption;
import com.schoolmanagement.homework.dto.HomeworkDtos.SectionRef;
import com.schoolmanagement.homework.dto.HomeworkDtos.ClassToday;
import com.schoolmanagement.homework.dto.HomeworkDtos.SubjectToday;
import com.schoolmanagement.homework.dto.HomeworkDtos.TeacherSummary;
import com.schoolmanagement.timetable.TimetableEntry;
import com.schoolmanagement.timetable.TimetableEntryRepository;
import com.schoolmanagement.people.assignment.TeacherAssignment;
import com.schoolmanagement.people.assignment.TeacherAssignmentRepository;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Homework, version 1, step one (owner, 2026-11-06). A teacher posts for their own assigned section and subject
 * (the same rule as marks), to one or more sections of a class at once, with up to three PDFs or images of at
 * most 5 MB each, their type checked from their content. The poster may edit it, change its files, post it
 * again for a new day, and delete it. The class teacher sees their class's homework. The admin and principal
 * have no homework (owner, 2026-11-06). Families see their own child's section only.
 * No grading, no hand-in, no mark-as-done.
 */
@Service
public class HomeworkService {

    public static final int MAX_FILES = 3;
    public static final int MAX_FILE_BYTES = 5 * 1024 * 1024;

    private final HomeworkRepository homework;
    private final HomeworkSectionRepository homeworkSections;
    private final HomeworkFileRepository files;
    private final AcademicStructureService academics;
    private final SubjectRepository subjects;
    private final SectionRepository sections;
    private final StaffRepository staff;
    private final TeacherAssignmentRepository assignments;
    private final AttendanceCalendarService calendar;
    private final FileStorage storage;
    private final TimetableEntryRepository timetable;
    private final CurrentUser currentUser;
    private final SchoolClock clock;

    public HomeworkService(HomeworkRepository homework, HomeworkSectionRepository homeworkSections,
                           HomeworkFileRepository files, AcademicStructureService academics,
                           SubjectRepository subjects, SectionRepository sections, StaffRepository staff,
                           TeacherAssignmentRepository assignments, AttendanceCalendarService calendar,
                           FileStorage storage, TimetableEntryRepository timetable, CurrentUser currentUser,
                           SchoolClock clock) {
        this.homework = homework;
        this.homeworkSections = homeworkSections;
        this.files = files;
        this.academics = academics;
        this.subjects = subjects;
        this.sections = sections;
        this.staff = staff;
        this.assignments = assignments;
        this.calendar = calendar;
        this.storage = storage;
        this.timetable = timetable;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    // =====================================================================
    // What the Post form offers
    // =====================================================================

    /** The caller's own (section, subject) pairs this year; empty for someone with no assignments. */
    @Transactional(readOnly = true)
    public List<PostOption> options() {
        Optional<Staff> me = signedInStaff();
        if (me.isEmpty()) {
            return List.of();
        }
        AcademicSession session = academics.requireCurrentSession();
        return assignments.findByStaffIdAndSessionId(me.get().getId(), session.getId()).stream()
                .map(a -> new PostOption(a.getSection().getSchoolClass().getUuid(), a.getSection().getSchoolClass().getName(),
                        a.getSection().getUuid(), a.getSection().getName(), a.getSubject().getUuid(), a.getSubject().getName()))
                .sorted(Comparator.comparing(PostOption::className).thenComparing(PostOption::sectionName)
                        .thenComparing(PostOption::subjectName))
                .toList();
    }

    /** The next day the school works after {@code from} (today if not given): working days and holidays. */
    @Transactional(readOnly = true)
    public LocalDate nextSchoolDay(LocalDate from) {
        LocalDate start = (from != null ? from : clock.today()).plusDays(1);
        AttendanceSettings week = calendar.settings();
        Set<LocalDate> holidays = calendar.holidayDatesBetween(start, start.plusDays(60));
        for (LocalDate day = start; day.isBefore(start.plusDays(60)); day = day.plusDays(1)) {
            if (week.isWorkingDay(day.getDayOfWeek()) && !holidays.contains(day)) {
                return day;
            }
        }
        return start;
    }

    // =====================================================================
    // Posting, changing and removing
    // =====================================================================

    @Transactional
    public HomeworkResponse post(HomeworkRequest request) {
        Staff me = requireStaff();
        AcademicSession session = academics.requireCurrentSession();
        Subject subject = findSubject(request.subjectId());
        List<Section> chosen = checkedSections(me, session, subject, request.sectionIds());
        requireDueDay(request.dueOn());
        Homework saved = homework.save(new Homework(session, chosen.getFirst().getSchoolClass(), subject, me,
                request.body().trim(), request.dueOn()));
        chosen.forEach(section -> homeworkSections.save(new HomeworkSection(saved, section)));
        return toResponses(List.of(saved)).getFirst();
    }

    /** The poster changes the text, the day, or the sections; the subject stays. */
    @Transactional
    public HomeworkResponse update(UUID id, HomeworkRequest request) {
        Homework item = find(id);
        Staff me = requirePoster(item);
        if (!item.getSubject().getUuid().equals(request.subjectId())) {
            throw new BusinessRuleException("The subject of a homework cannot be changed; post a new one instead.");
        }
        List<Section> chosen = checkedSections(me, item.getSession(), item.getSubject(), request.sectionIds());
        if (!chosen.getFirst().getSchoolClass().getId().equals(item.getSchoolClass().getId())) {
            throw new BusinessRuleException("A homework stays with its class; post a new one for another class.");
        }
        if (!request.dueOn().equals(item.getDueOn())) {
            requireDueDay(request.dueOn());
        }
        item.change(request.body().trim(), request.dueOn());
        homework.save(item);
        List<HomeworkSection> current = homeworkSections.findForHomework(List.of(item.getId()));
        Set<Long> wanted = chosen.stream().map(Section::getId).collect(Collectors.toSet());
        current.stream().filter(s -> !wanted.contains(s.getSection().getId())).forEach(homeworkSections::delete);
        Set<Long> have = current.stream().map(s -> s.getSection().getId()).collect(Collectors.toSet());
        chosen.stream().filter(s -> !have.contains(s.getId())).forEach(s -> homeworkSections.save(new HomeworkSection(item, s)));
        return toResponses(List.of(item)).getFirst();
    }

    /** The same homework, sections and attachments for a new day, posted as new by the poster. */
    @Transactional
    public HomeworkResponse repeat(UUID id, LocalDate dueOn) {
        Homework original = find(id);
        Staff me = requirePoster(original);
        requireDueDay(dueOn);
        List<Section> sameSections = homeworkSections.findForHomework(List.of(original.getId())).stream()
                .map(HomeworkSection::getSection).toList();
        checkedSections(me, academics.requireCurrentSession(), original.getSubject(),
                sameSections.stream().map(Section::getUuid).toList());
        Homework copy = homework.save(new Homework(academics.requireCurrentSession(), original.getSchoolClass(),
                original.getSubject(), me, original.getBody(), dueOn));
        sameSections.forEach(section -> homeworkSections.save(new HomeworkSection(copy, section)));
        Long schoolId = TenantContext.require();
        for (HomeworkFile file : files.findForHomework(List.of(original.getId()))) {
            storage.read(schoolId, file.getStorageKey()).ifPresent(bytes -> {
                String key = storage.store(schoolId, "homework", extensionOf(file.getContentType()), bytes);
                files.save(new HomeworkFile(copy, key, file.getFileName(), file.getContentType(), file.getSizeBytes()));
            });
        }
        return toResponses(List.of(copy)).getFirst();
    }

    /** Only the teacher who posted it deletes it. */
    @Transactional
    public void delete(UUID id) {
        Homework item = find(id);
        requirePoster(item);
        Long schoolId = TenantContext.require();
        for (HomeworkFile file : files.findForHomework(List.of(item.getId()))) {
            storage.delete(schoolId, file.getStorageKey());
        }
        homework.delete(item);
    }

    // =====================================================================
    // Attachments
    // =====================================================================

    @Transactional
    public HomeworkResponse addFile(UUID homeworkId, String fileName, byte[] bytes) {
        Homework item = find(homeworkId);
        requirePoster(item);
        if (files.countByHomeworkId(item.getId()) >= MAX_FILES) {
            throw new BusinessRuleException("A homework can have at most %d attachments.".formatted(MAX_FILES));
        }
        if (bytes.length == 0) {
            throw new BusinessRuleException("The file is empty.");
        }
        if (bytes.length > MAX_FILE_BYTES) {
            throw new BusinessRuleException("Each attachment must be 5 MB or less.");
        }
        // The type comes from the file's own bytes, never its name: a PDF, JPEG, PNG or WebP, nothing else.
        String contentType = detectType(bytes)
                .orElseThrow(() -> new BusinessRuleException("Only a PDF or a photo (JPEG, PNG or WebP) can be attached."));
        String key = storage.store(TenantContext.require(), "homework", extensionOf(contentType), bytes);
        files.save(new HomeworkFile(item, key, cleanName(fileName, contentType), contentType, bytes.length));
        return toResponses(List.of(item)).getFirst();
    }

    @Transactional
    public HomeworkResponse removeFile(UUID fileId) {
        HomeworkFile file = files.findByUuid(fileId).orElseThrow(() -> ResourceNotFoundException.of("Attachment", fileId));
        Homework item = file.getHomework();
        requirePoster(item);
        storage.delete(TenantContext.require(), file.getStorageKey());
        files.delete(file);
        return toResponses(List.of(item)).getFirst();
    }

    /** For staff: the poster, or the class teacher of one of its sections. */
    @Transactional(readOnly = true)
    public FileContent staffFile(UUID fileId) {
        HomeworkFile file = files.findByUuid(fileId).orElseThrow(() -> ResourceNotFoundException.of("Attachment", fileId));
        Homework item = file.getHomework();
        boolean allowed = signedInStaff().map(me -> me.getId().equals(item.getPostedBy().getId())
                || classTeacherSections(me).stream().anyMatch(s -> homeworkSections.existsByHomeworkIdAndSectionId(item.getId(), s.getId())))
                .orElse(false);
        if (!allowed) {
            throw ResourceNotFoundException.of("Attachment", fileId);
        }
        return content(file);
    }

    // =====================================================================
    // Lists
    // =====================================================================

    /** The staff Homework page: their own, and their class's as class teacher. */
    @Transactional(readOnly = true)
    public HomeworkLists lists() {
        AcademicSession session = academics.requireCurrentSession();
        Optional<Staff> me = signedInStaff();
        List<HomeworkResponse> mine = me.map(s -> toResponses(homework.findPostedBy(session.getId(), s.getId()))).orElse(List.of());
        List<Section> myClass = me.map(this::classTeacherSections).orElse(List.of());
        List<HomeworkResponse> classList = myClass.isEmpty() ? List.of()
                : toResponses(homework.findForSections(session.getId(), myClass.stream().map(Section::getId).toList()));
        return new HomeworkLists(mine, myClass.stream().map(Section::displayName).toList(), classList);
    }

    /**
     * The teacher's dashboard card: homework they posted this week (Monday on), and for each section they are
     * class teacher of, today's subjects on its timetable and whether homework was set for each today.
     */
    @Transactional(readOnly = true)
    public TeacherSummary summary() {
        AcademicSession session = academics.requireCurrentSession();
        Staff me = requireStaff();
        LocalDate today = clock.today();
        LocalDate monday = today.with(java.time.DayOfWeek.MONDAY);
        java.time.ZoneId zone = clock.zone();
        int thisWeek = (int) homework.findPostedBy(session.getId(), me.getId()).stream()
                .filter(h -> h.getCreatedAt() != null && !h.getCreatedAt().atZone(zone).toLocalDate().isBefore(monday))
                .count();
        List<ClassToday> classes = new ArrayList<>();
        for (Section section : classTeacherSections(me)) {
            Set<Long> setToday = homework.findForSections(session.getId(), List.of(section.getId())).stream()
                    .filter(h -> h.getCreatedAt() != null && h.getCreatedAt().atZone(zone).toLocalDate().equals(today))
                    .map(h -> h.getSubject().getId())
                    .collect(Collectors.toSet());
            List<SubjectToday> subjectsToday = timetable.findForSection(section.getId(), session.getId()).stream()
                    .filter(e -> e.day() == today.getDayOfWeek())
                    .map(TimetableEntry::getSubject)
                    .filter(distinctBy())
                    .map(s -> new SubjectToday(s.getName(), setToday.contains(s.getId())))
                    .toList();
            classes.add(new ClassToday(section.displayName(), subjectsToday));
        }
        return new TeacherSummary(thisWeek, monday, classes);
    }

    private static java.util.function.Predicate<Subject> distinctBy() {
        Set<Long> seen = new java.util.HashSet<>();
        return subject -> seen.add(subject.getId());
    }

    /** One section's homework this year, soonest due first, for its students and their parents. */
    @Transactional(readOnly = true)
    public List<HomeworkResponse> forSection(Section section) {
        AcademicSession session = academics.requireCurrentSession();
        return toResponses(homework.findForSections(session.getId(), List.of(section.getId()))).stream()
                .sorted(Comparator.comparing(HomeworkResponse::dueOn))
                .toList();
    }

    /** An attachment for a family: only when its homework was set for this section. */
    @Transactional(readOnly = true)
    public FileContent fileForSection(UUID fileId, Section section) {
        HomeworkFile file = files.findByUuid(fileId).orElseThrow(() -> ResourceNotFoundException.of("Attachment", fileId));
        if (!homeworkSections.existsByHomeworkIdAndSectionId(file.getHomework().getId(), section.getId())) {
            throw ResourceNotFoundException.of("Attachment", fileId);
        }
        return content(file);
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private List<Section> checkedSections(Staff me, AcademicSession session, Subject subject, List<UUID> sectionIds) {
        List<UUID> unique = new ArrayList<>(new LinkedHashSet<>(sectionIds));
        List<Section> chosen = unique.stream().map(academics::findSection).toList();
        Long classId = chosen.getFirst().getSchoolClass().getId();
        if (chosen.stream().anyMatch(s -> !s.getSchoolClass().getId().equals(classId))) {
            throw new BusinessRuleException("Tick sections of one class only; post separately for another class.");
        }
        Set<String> mine = assignments.findByStaffIdAndSessionId(me.getId(), session.getId()).stream()
                .map(a -> a.getSection().getId() + ":" + a.getSubject().getId())
                .collect(Collectors.toSet());
        for (Section section : chosen) {
            if (!mine.contains(section.getId() + ":" + subject.getId())) {
                throw new org.springframework.security.access.AccessDeniedException(
                        "You do not teach %s in %s.".formatted(subject.getName(), section.displayName()));
            }
        }
        return chosen;
    }

    private void requireDueDay(LocalDate dueOn) {
        if (dueOn.isBefore(clock.today())) {
            throw new BusinessRuleException("The due day cannot be in the past.");
        }
    }

    /** The caller's own homework, for the alert service's Send now. */
    Homework requireOwn(UUID id) {
        Homework item = find(id);
        requirePoster(item);
        return item;
    }

    HomeworkResponse view(Homework item) {
        return toResponses(List.of(item)).getFirst();
    }

    private Staff requirePoster(Homework item) {
        Staff me = requireStaff();
        if (!me.getId().equals(item.getPostedBy().getId())) {
            throw new org.springframework.security.access.AccessDeniedException("Only the teacher who posted it can change it.");
        }
        return me;
    }

    private Staff requireStaff() {
        return signedInStaff().orElseThrow(() ->
                new org.springframework.security.access.AccessDeniedException("Only a member of staff can post homework."));
    }

    private Optional<Staff> signedInStaff() {
        Long userId = currentUser.id();
        return userId == null ? Optional.empty() : staff.findByUserId(userId);
    }

    private List<Section> classTeacherSections(Staff me) {
        return sections.findAllByClassTeacherIdAndDeletedAtIsNull(me.getId());
    }

    private Homework find(UUID id) {
        return homework.findByUuid(id).orElseThrow(() -> ResourceNotFoundException.of("Homework", id));
    }

    private Subject findSubject(UUID id) {
        return subjects.findByUuid(id).orElseThrow(() -> ResourceNotFoundException.of("Subject", id));
    }

    private FileContent content(HomeworkFile file) {
        byte[] bytes = storage.read(TenantContext.require(), file.getStorageKey())
                .orElseThrow(() -> ResourceNotFoundException.of("Attachment", file.getUuid()));
        return new FileContent(file.getFileName(), file.getContentType(), bytes);
    }

    private List<HomeworkResponse> toResponses(List<Homework> items) {
        if (items.isEmpty()) {
            return List.of();
        }
        List<Long> ids = items.stream().map(Homework::getId).toList();
        Map<Long, List<SectionRef>> sectionsOf = homeworkSections.findForHomework(ids).stream()
                .collect(Collectors.groupingBy(s -> s.getHomework().getId(), Collectors.mapping(
                        s -> new SectionRef(s.getSection().getUuid(), s.getSection().displayName()), Collectors.toList())));
        Map<Long, List<FileRef>> filesOf = files.findForHomework(ids).stream()
                .collect(Collectors.groupingBy(f -> f.getHomework().getId(), Collectors.mapping(
                        f -> new FileRef(f.getUuid(), f.getFileName(), f.getContentType(), f.getSizeBytes()), Collectors.toList())));
        Long myId = signedInStaff().map(Staff::getId).orElse(null);
        return items.stream().map(h -> {
            boolean mine = h.getPostedBy().getId().equals(myId);
            List<SectionRef> refs = new ArrayList<>(sectionsOf.getOrDefault(h.getId(), List.of()));
            refs.sort(Comparator.comparing(SectionRef::name));
            return new HomeworkResponse(h.getUuid(), h.getSchoolClass().getUuid(), h.getSchoolClass().getName(),
                    h.getSubject().getUuid(), h.getSubject().getName(), refs, h.getBody(), h.getDueOn(),
                    h.getPostedBy().fullName(), mine,
                    filesOf.getOrDefault(h.getId(), List.of()), h.getCreatedAt(), h.getSentNowAt());
        }).toList();
    }

    /** PDF, or one of the image types photos already accept, from the file's first bytes. */
    static Optional<String> detectType(byte[] bytes) {
        if (bytes.length >= 5 && bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F' && bytes[4] == '-') {
            return Optional.of("application/pdf");
        }
        return ImageType.detect(bytes).map(ImageType::contentType);
    }

    private static String extensionOf(String contentType) {
        return switch (contentType) {
            case "application/pdf" -> "pdf";
            case "image/png" -> "png";
            case "image/webp" -> "webp";
            default -> "jpg";
        };
    }

    /** The name shown to families: the uploaded one without folders, else "Attachment.pdf". */
    private static String cleanName(String fileName, String contentType) {
        String name = fileName == null ? "" : fileName.replaceAll(".*[\\\\/]", "").trim();
        if (name.isEmpty()) {
            name = "Attachment." + extensionOf(contentType);
        }
        return name.length() > 200 ? name.substring(name.length() - 200) : name;
    }
}
