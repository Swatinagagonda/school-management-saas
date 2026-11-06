package com.schoolmanagement.people.admission;

import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.storage.FileStorage;
import com.schoolmanagement.people.admission.dto.AdmissionFormPrint;
import com.schoolmanagement.people.guardian.dto.GuardianResponse;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.platform.school.PrintLetterheadService;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The admission form as a PDF to download (owner, 2026-11-06), named with the student's name and admission
 * number: "Admission-Form-Nikhil-Iyer-ADM-2026-000021.pdf". The same content as the printed form.
 */
@Service
public class AdmissionFormPdfService {

    /** The PDF and the name to save it under. */
    public record FormFile(String fileName, byte[] pdf) {
    }

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    private final AdmissionFormService forms;
    private final StudentRepository students;
    private final FileStorage files;
    private final PrintLetterheadService letterheads;

    public AdmissionFormPdfService(AdmissionFormService forms, StudentRepository students, FileStorage files,
                                   PrintLetterheadService letterheads) {
        this.forms = forms;
        this.students = students;
        this.files = files;
        this.letterheads = letterheads;
    }

    @Transactional(readOnly = true)
    public FormFile form(UUID studentId) {
        AdmissionFormPrint print = forms.print(studentId);
        StudentDetail s = print.student();
        Long schoolId = TenantContext.require();
        byte[] photo = students.findByUuid(studentId)
                .orElseThrow(() -> ResourceNotFoundException.of("Student", studentId))
                .getPhotoUrl() instanceof String key ? files.read(schoolId, key).orElse(null) : null;

        List<AdmissionFormPdf.Field> student = List.of(
                new AdmissionFormPdf.Field("Full name", s.fullName()),
                new AdmissionFormPdf.Field("Date of birth", day(s.dateOfBirth())),
                new AdmissionFormPdf.Field("Gender", s.gender() == null ? null : words(s.gender().name())),
                new AdmissionFormPdf.Field("Blood group", s.bloodGroup()),
                new AdmissionFormPdf.Field("Nationality", s.nationality()),
                new AdmissionFormPdf.Field("Religion", s.religion()),
                new AdmissionFormPdf.Field("Admission date", day(s.admissionDate())),
                new AdmissionFormPdf.Field("Previous school", s.previousSchool()));
        List<AdmissionFormPdf.Field> placement = List.of(
                new AdmissionFormPdf.Field("Session", print.sessionName()),
                new AdmissionFormPdf.Field("Class", print.className() == null ? "Not yet placed" : print.className() + " – " + print.sectionName()),
                new AdmissionFormPdf.Field("Roll no.", print.rollNumber()));
        List<AdmissionFormPdf.Field> contact = List.of(
                new AdmissionFormPdf.Field("Address", Stream.of(s.address(), s.city()).filter(v -> v != null && !v.isBlank())
                        .collect(Collectors.joining(", "))),
                new AdmissionFormPdf.Field("Phone", s.phone()),
                new AdmissionFormPdf.Field("Email", s.email()));
        List<AdmissionFormPdf.Parent> parents = s.guardians().stream()
                .sorted(Comparator.comparing(GuardianResponse::primary).reversed())
                .map(g -> new AdmissionFormPdf.Parent(words(g.relationship().name()), g.fullName(), g.phone(), g.occupation(), notes(g)))
                .toList();

        byte[] pdf = AdmissionFormPdf.write(letterheads.head(), s.admissionNumber(), photo, student, placement, contact, parents);
        return new FormFile(fileName("Admission-Form", s.fullName(), s.admissionNumber()), pdf);
    }

    /** "Admission-Form-Nikhil-Iyer-ADM-2026-000021.pdf": letters and digits only, words joined by hyphens. */
    public static String fileName(String kind, String studentName, String admissionNumber) {
        String name = String.join("-", Stream.of(kind, studentName, admissionNumber)
                .map(part -> part.replaceAll("[^\\p{L}\\p{N}]+", "-").replaceAll("^-|-$", ""))
                .filter(part -> !part.isEmpty())
                .toList());
        return name + ".pdf";
    }

    private static String notes(GuardianResponse g) {
        List<String> notes = new ArrayList<>();
        if (g.primary()) notes.add("Primary contact");
        if (g.emergencyContact()) notes.add("Emergency contact");
        if (g.canPickup()) notes.add("May collect");
        return notes.isEmpty() ? null : String.join(", ", notes);
    }

    private static String day(LocalDate date) {
        return date == null ? null : DAY.format(date);
    }

    private static String words(String constant) {
        String lower = constant.toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }
}
