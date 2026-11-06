package com.schoolmanagement.people.staff;

import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.storage.FileStorage;
import com.schoolmanagement.people.admission.AdmissionFormPdf;
import com.schoolmanagement.people.admission.AdmissionFormPdf.Field;
import com.schoolmanagement.people.admission.AdmissionFormPdf.Section;
import com.schoolmanagement.people.admission.AdmissionFormPdfService;
import com.schoolmanagement.platform.school.PrintLetterheadService;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A staff member's joining form as a PDF (owner, 2026-11-07), like the admission form: the person with
 * their photo, the employment, address and contact, and a declaration with signature lines. Named
 * "Joining-Form-<name>-<employee no.>.pdf". No salary on it: it is handed to the person and filed.
 */
@Service
public class JoiningFormService {

    /** The PDF and the name to save it under. */
    public record FormFile(String fileName, byte[] pdf) {
    }

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd-MM-yyyy");
    private static final String DECLARATION = "I declare that the information given above is correct to the best of my "
            + "knowledge, and I agree to follow the rules of the school. I will tell the school office if any of it changes.";

    private final StaffRepository staff;
    private final FileStorage files;
    private final PrintLetterheadService letterheads;

    public JoiningFormService(StaffRepository staff, FileStorage files, PrintLetterheadService letterheads) {
        this.staff = staff;
        this.files = files;
        this.letterheads = letterheads;
    }

    @Transactional(readOnly = true)
    public FormFile form(UUID staffId) {
        Staff s = staff.findByUuid(staffId).filter(m -> !m.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Staff", staffId));
        Long schoolId = TenantContext.require();
        byte[] photo = s.getPhotoUrl() == null ? null : files.read(schoolId, s.getPhotoUrl()).orElse(null);

        Section person = new Section("The staff member", List.of(
                new Field("Full name", s.fullName()),
                new Field("Date of birth", day(s.getDateOfBirth())),
                new Field("Gender", s.getGender() == null ? null : words(s.getGender().name())),
                new Field("Blood group", s.getBloodGroup()),
                new Field("Qualification", s.getQualification()),
                new Field("Experience", s.getExperienceYears() == null ? null : s.getExperienceYears() + " years")), 3);
        Section job = new Section("Employment", List.of(
                new Field("Designation", s.getDesignation()),
                new Field("Department", s.getDepartment()),
                new Field("Staff type", s.getStaffType() == null ? null : words(s.getStaffType().name())),
                new Field("Joining date", day(s.getJoiningDate())),
                new Field("Campus", s.getCampus() == null ? null : s.getCampus().getName())), 3);
        Section contact = new Section("Address and contact", List.of(
                new Field("Address", Stream.of(s.getAddress(), s.getCity()).filter(v -> v != null && !v.isBlank())
                        .collect(Collectors.joining(", "))),
                new Field("Phone", s.getPhone()),
                new Field("Email", s.getEmail())), 2);

        byte[] pdf = AdmissionFormPdf.form(letterheads.head(), "Joining form", "Employee no. " + s.getEmployeeNumber(),
                photo, person, List.of(job, contact), null, DECLARATION, "Signature of the staff member",
                "Signature of the principal");
        return new FormFile(AdmissionFormPdfService.fileName("Joining-Form", s.fullName(), s.getEmployeeNumber()), pdf);
    }

    private static String day(LocalDate date) {
        return date == null ? null : DAY.format(date);
    }

    private static String words(String constant) {
        String lower = constant.toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }
}
