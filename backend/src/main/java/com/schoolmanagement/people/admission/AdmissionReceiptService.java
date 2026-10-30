package com.schoolmanagement.people.admission;

import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.storage.FileStorage;
import com.schoolmanagement.finance.dto.Letterhead;
import com.schoolmanagement.people.admission.dto.AdmissionFormPrint;
import com.schoolmanagement.people.guardian.dto.GuardianResponse;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * The admission receipt as a PDF, for the family.
 *
 * <p>Built from {@link AdmissionFormService#print}, the same details the
 * printed admission form shows, so the two cannot disagree; and, like it,
 * for a student of any status, since it records an admission that happened.
 * Another school's student is a 404 here exactly as there.
 */
@Service
public class AdmissionReceiptService {

    /** The PDF and the name to save it under. */
    public record ReceiptFile(String fileName, byte[] pdf) {
    }

    private final AdmissionFormService forms;
    private final SchoolRepository schools;
    private final FileStorage files;

    public AdmissionReceiptService(AdmissionFormService forms, SchoolRepository schools, FileStorage files) {
        this.forms = forms;
        this.schools = schools;
        this.files = files;
    }

    @Transactional(readOnly = true)
    public ReceiptFile receipt(UUID studentId) {
        AdmissionFormPrint print = forms.print(studentId);
        StudentDetail student = print.student();

        List<AdmissionReceiptPdf.Row> rows = new ArrayList<>();
        rows.add(new AdmissionReceiptPdf.Row("Admission no.", student.admissionNumber()));
        rows.add(new AdmissionReceiptPdf.Row("Date of admission", AdmissionReceiptPdf.day(student.admissionDate())));
        if (print.sessionName() != null) {
            rows.add(new AdmissionReceiptPdf.Row("Session", print.sessionName()));
        }
        rows.add(new AdmissionReceiptPdf.Row("Student's name", student.fullName()));
        rows.add(new AdmissionReceiptPdf.Row("Date of birth", AdmissionReceiptPdf.day(student.dateOfBirth())));
        if (student.gender() != null) {
            rows.add(new AdmissionReceiptPdf.Row("Gender", words(student.gender().name())));
        }
        rows.add(new AdmissionReceiptPdf.Row("Class and section", print.className() == null
                ? "Not yet placed in a class"
                : print.className() + " – " + print.sectionName()));
        if (print.rollNumber() != null && !print.rollNumber().isBlank()) {
            rows.add(new AdmissionReceiptPdf.Row("Roll no.", print.rollNumber()));
        }

        // The primary guardian first.
        List<AdmissionReceiptPdf.Parent> parents = student.guardians().stream()
                .sorted(Comparator.comparing(GuardianResponse::primary).reversed())
                .map(g -> new AdmissionReceiptPdf.Parent(g.fullName(), words(g.relationship().name()), g.phone()))
                .toList();

        byte[] pdf = AdmissionReceiptPdf.write(school(print.letterhead()), student.fullName(), rows, parents,
                print.printedOn());
        String number = student.admissionNumber().replaceAll("[^A-Za-z0-9]+", "-").replaceAll("^-|-$", "");
        return new ReceiptFile("admission-receipt-" + number + ".pdf", pdf);
    }

    private AdmissionReceiptPdf.School school(Letterhead letterhead) {
        Long schoolId = TenantContext.require();
        School school = schools.findById(schoolId)
                .orElseThrow(() -> ResourceNotFoundException.of("School", schoolId));
        byte[] logo = Optional.ofNullable(school.getLogoUrl())
                .flatMap(key -> files.read(schoolId, key))
                .orElse(null);
        String address = joined(", ", letterhead.address(), letterhead.city());
        String contact = joined("   ·   ",
                blank(letterhead.phone()) ? null : "Phone: " + letterhead.phone(),
                blank(letterhead.email()) ? null : "Email: " + letterhead.email());
        return new AdmissionReceiptPdf.School(letterhead.name(), address, contact, logo);
    }

    /** "MOTHER" as "Mother". */
    private static String words(String constant) {
        String lower = constant.toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static String joined(String between, String... parts) {
        String joined = String.join(between, Stream.of(parts)
                .filter(Objects::nonNull)
                .map(String::strip)
                .filter(part -> !part.isEmpty())
                .toList());
        return joined.isEmpty() ? null : joined;
    }
}
