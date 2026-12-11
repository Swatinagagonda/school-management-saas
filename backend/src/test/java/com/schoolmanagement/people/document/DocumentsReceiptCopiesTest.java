package com.schoolmanagement.people.document;

import com.schoolmanagement.common.pdf.PdfLetterhead;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The document receipt in two copies (owner, 2026-12-11: "document receipt also keep school copy and parent copy");
 * a staff member's receipt, which shares the drawing, stays one copy with no mark.
 */
@DisplayName("Document receipt: a parent copy and a school copy")
class DocumentsReceiptCopiesTest {

    private static final PdfLetterhead.Head SCHOOL =
            new PdfLetterhead.Head("Green Valley School", "Bengaluru", "080 1234 5678", null, null, false, "Printed today");
    private static final List<DocumentsProofPdf.Detail> DETAILS = List.of(new DocumentsProofPdf.Detail("Student's name", "Asha Rao"));
    private static final List<DocumentsProofPdf.Line> LINES =
            List.of(new DocumentsProofPdf.Line("Birth certificate", "Received", "Copy", "11-12-2026", "Mahesh", null));

    @Test
    @DisplayName("a student's document receipt is two pages: Parent copy, then School copy")
    void twoCopies() throws Exception {
        byte[] pdf = DocumentsProofPdf.write(SCHOOL, "Asha Rao", DETAILS, LINES);
        try (var document = Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).isEqualTo(2);
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setStartPage(1);
            stripper.setEndPage(1);
            assertThat(stripper.getText(document)).contains("PARENT COPY").contains("Birth certificate").doesNotContain("SCHOOL COPY");
            stripper.setStartPage(2);
            stripper.setEndPage(2);
            assertThat(stripper.getText(document)).contains("SCHOOL COPY").contains("Birth certificate");
        }
    }

    @Test
    @DisplayName("a staff member's document receipt stays one page with no copy mark")
    void staffOneCopy() throws Exception {
        byte[] pdf = DocumentsProofPdf.write(SCHOOL, "Meena", DETAILS, LINES, "The school has received these documents.");
        try (var document = Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).isEqualTo(1);
            assertThat(new PDFTextStripper().getText(document)).doesNotContain("COPY");
        }
    }
}
