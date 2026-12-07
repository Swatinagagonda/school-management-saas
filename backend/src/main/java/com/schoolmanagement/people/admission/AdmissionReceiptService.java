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
    private final com.schoolmanagement.platform.school.PrintLetterheadService letterheads;
    private final com.schoolmanagement.finance.InvoiceService invoices;
    private final com.schoolmanagement.finance.PaymentService payments;
    private final com.schoolmanagement.security.CurrentUser currentUser;

    public AdmissionReceiptService(AdmissionFormService forms,
                                   com.schoolmanagement.platform.school.PrintLetterheadService letterheads,
                                   com.schoolmanagement.finance.InvoiceService invoices,
                                   com.schoolmanagement.finance.PaymentService payments,
                                   com.schoolmanagement.security.CurrentUser currentUser) {
        this.forms = forms;
        this.letterheads = letterheads;
        this.invoices = invoices;
        this.payments = payments;
        this.currentUser = currentUser;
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

        byte[] pdf = AdmissionReceiptPdf.write(letterheads.head(), student.fullName(), rows, parents, fees(studentId));
        String number = student.admissionNumber().replaceAll("[^A-Za-z0-9]+", "-").replaceAll("^-|-$", "");
        return new ReceiptFile("admission-receipt-" + number + ".pdf", pdf);
    }

    /**
     * The fees paid at admission (owner, 2026-12-07): the student's first fee bill, line by line, what was paid
     * against it with the receipt numbers, and what is left. Only for a reader who may see fee bills (a teacher
     * printing this receipt sees no money); empty when no bill was made yet.
     */
    private List<AdmissionReceiptPdf.Row> fees(UUID studentId) {
        if (!currentUser.has("invoice:read")) {
            return List.of();
        }
        var first = invoices.forStudent(studentId).stream()
                .filter(bill -> bill.status() != com.schoolmanagement.finance.InvoiceStatus.VOID)
                .min(Comparator.comparing(com.schoolmanagement.finance.dto.InvoiceSummary::billingPeriod));
        if (first.isEmpty()) {
            return List.of();
        }
        var bill = invoices.get(first.get().id());
        List<AdmissionReceiptPdf.Row> rows = new ArrayList<>();
        rows.add(new AdmissionReceiptPdf.Row("Fee bill", bill.invoiceNumber()));
        for (var item : bill.items()) {
            java.math.BigDecimal off = new java.math.BigDecimal(item.discountAmount());
            rows.add(new AdmissionReceiptPdf.Row(item.description(), rupees(item.netAmount())
                    + (off.signum() > 0 ? " (after a discount of " + rupees(item.discountAmount()) + ")" : "")));
        }
        rows.add(new AdmissionReceiptPdf.Row("Total", rupees(bill.netAmount())));
        // The student's list carries no allocations, so each completed payment is read in full.
        payments.forStudent(studentId).stream()
                .filter(p -> !p.reversal() && p.status() == com.schoolmanagement.finance.PaymentStatus.COMPLETED)
                .map(p -> payments.get(p.id()))
                .filter(p -> p.allocations().stream().anyMatch(a -> a.invoiceId().equals(bill.id())))
                .forEach(p -> rows.add(new AdmissionReceiptPdf.Row("Paid", rupees(p.amount()) + " · receipt "
                        + p.receiptNumber() + " · " + words(p.method().name()) + " · " + AdmissionReceiptPdf.day(p.paymentDate()))));
        rows.add(new AdmissionReceiptPdf.Row("Balance", rupees(bill.balanceAmount())));
        return rows;
    }

    private static String rupees(String amount) {
        return com.schoolmanagement.messaging.AlertTexts.rupees(new java.math.BigDecimal(amount));
    }

    /** "MOTHER" as "Mother". */
    private static String words(String constant) {
        String lower = constant.toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }
}
