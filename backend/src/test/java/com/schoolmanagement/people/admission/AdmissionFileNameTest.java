package com.schoolmanagement.people.admission;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The admission papers are named with the student's name and admission number (owner, 2026-11-06). */
@DisplayName("Admission paper file names")
class AdmissionFileNameTest {

    @Test
    @DisplayName("Admission-Form-Nikhil-Iyer-ADM-2026-000021.pdf, and the same for the documents receipt")
    void names() {
        assertThat(AdmissionFormPdfService.fileName("Admission-Form", "Nikhil Iyer", "ADM-2026-000021"))
                .isEqualTo("Admission-Form-Nikhil-Iyer-ADM-2026-000021.pdf");
        assertThat(AdmissionFormPdfService.fileName("Documents-Receipt", "Nikhil Iyer", "ADM-2026-000021"))
                .isEqualTo("Documents-Receipt-Nikhil-Iyer-ADM-2026-000021.pdf");
        assertThat(AdmissionFormPdfService.fileName("Admission-Form", "Anne-Marie  D'Souza", "ADM/2026/7"))
                .isEqualTo("Admission-Form-Anne-Marie-D-Souza-ADM-2026-7.pdf");
    }
}
