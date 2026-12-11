package com.schoolmanagement.people.admission;

import com.schoolmanagement.common.pdf.PdfLetterhead;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The admission form in two copies (owner, 2026-12-11: "keep parent copy and school copy"): one page each, marked;
 * the staff joining form, which shares the drawing, stays one page with no mark.
 */
@DisplayName("Admission form: a parent copy and a school copy")
class AdmissionFormCopiesTest {

    private static final PdfLetterhead.Head SCHOOL =
            new PdfLetterhead.Head("Green Valley School", "Bengaluru", "080 1234 5678", null, null, false, "Printed today");

    @Test
    @DisplayName("the admission form is two pages: Parent copy, then School copy")
    void twoCopies() throws Exception {
        byte[] pdf = AdmissionFormPdf.write(SCHOOL, "SAI-2026-000006", null,
                List.of(new AdmissionFormPdf.Field("Name", "Asha Rao")), List.of(), List.of(),
                List.of(new AdmissionFormPdf.Parent("Father", "Ravi Rao", "+919845000111", null, null)));
        try (var document = Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).isEqualTo(2);
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setStartPage(1);
            stripper.setEndPage(1);
            assertThat(stripper.getText(document)).contains("PARENT COPY").contains("Asha Rao").doesNotContain("SCHOOL COPY");
            stripper.setStartPage(2);
            stripper.setEndPage(2);
            assertThat(stripper.getText(document)).contains("SCHOOL COPY").contains("Asha Rao");
        }
    }

    @Test
    @DisplayName("a form without copies (the staff joining form) stays one page with no copy mark")
    void oneCopy() throws Exception {
        byte[] pdf = AdmissionFormPdf.form(SCHOOL, "Joining form", "Employee no. E-1", null,
                new AdmissionFormPdf.Section("The person", List.of(new AdmissionFormPdf.Field("Name", "Meena")), 3),
                List.of(), null, "I declare.", "Signature", "Principal");
        try (var document = Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).isEqualTo(1);
            assertThat(new PDFTextStripper().getText(document)).doesNotContain("COPY");
        }
    }
}
