package com.schoolmanagement.people.idcard;

import com.schoolmanagement.common.error.BusinessRuleException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A style copied from a ready-made design keeps that design's layout (owner, 2026-12-11, "ok a": "I chose this, but
 * editing shows a different design"). It is drawn by that design, in the style's own choices.
 */
@DisplayName("Card styles: a copy keeps the design it came from")
class IdCardStyleBaseTest {

    private static IdCardStyleOptions copy(String base, String colour, String logo, String shape, Boolean back,
                                           List<String> details, String schoolName) {
        return new IdCardStyleOptions("UPRIGHT", colour, null, null, null, null, null, details, null, shape, null, null,
                null, logo, null, null, null, null, back, null, null, null, null, schoolName, base);
    }

    @Test
    @DisplayName("a Classic copy is drawn as Classic, in its colour, logo side and details, never with a back")
    void classic() {
        IdCardDesignPolicy.Chosen chosen = IdCardService.fromStyle(IdCardDesignPolicy.DEFAULT, BuiltInDesigns.Kind.STUDENT,
                copy("CLASSIC", "#7A1F2B", "LEFT", "ROUND", true, List.of("ROLL_NUMBER", "BLOOD_GROUP"), null));
        assertThat(chosen.look()).isEqualTo("CLASSIC");
        assertThat(chosen.brandColour()).isEqualTo("#7A1F2B");
        assertThat(chosen.logoPosition()).isEqualTo("HEADER_LEFT");
        assertThat(chosen.fields()).containsExactly("ROLL_NUMBER", "BLOOD_GROUP");
        assertThat(chosen.back()).isFalse();
        // Staff cards keep what the school saved.
        assertThat(chosen.staffLook()).isEqualTo(IdCardDesignPolicy.DEFAULT.staffLook());
        assertThat(chosen.staffBrandColour()).isEqualTo(IdCardDesignPolicy.DEFAULT.staffBrandColour());
    }

    @Test
    @DisplayName("a Modern upright staff copy carries its photo shape, back and school name, for staff cards only")
    void modernStaff() {
        IdCardDesignPolicy.Chosen chosen = IdCardService.fromStyle(IdCardDesignPolicy.DEFAULT, BuiltInDesigns.Kind.STAFF,
                copy("MODERN_UPRIGHT", "#1F4E3D", "RIGHT", "ROUND", true, List.of(), "OWN_LINE"));
        assertThat(chosen.staffLook()).isEqualTo("MODERN_UPRIGHT");
        assertThat(chosen.staffBrandColour()).isEqualTo("#1F4E3D");
        assertThat(chosen.staffPhotoShape()).isEqualTo("ROUND");
        assertThat(chosen.staffBack()).isTrue();
        assertThat(chosen.staffSchoolName()).isEqualTo("OWN_LINE");
        // No details chosen: the school's staff details stay.
        assertThat(chosen.staffFields()).isEqualTo(IdCardDesignPolicy.DEFAULT.staffFields());
        assertThat(chosen.look()).isEqualTo(IdCardDesignPolicy.DEFAULT.look());
    }

    @Test
    @DisplayName("the base must be one of the ready-made designs; none at all keeps the style's own layout")
    void baseChecked() {
        assertThatThrownBy(() -> IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT,
                copy("FANCY", null, null, null, null, List.of("ROLL_NUMBER"), null)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("Choose a design");
        assertThat(IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT,
                copy("MODERN_SIDEWAYS", null, null, null, null, List.of("ROLL_NUMBER"), null)).base()).isEqualTo("MODERN_SIDEWAYS");
        assertThat(IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT,
                copy(null, null, null, null, null, List.of("ROLL_NUMBER"), null)).base()).isNull();
    }
}
