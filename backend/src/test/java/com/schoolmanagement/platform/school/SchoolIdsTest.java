package com.schoolmanagement.platform.school;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** SCH and the running number, at least three digits (owner, 2026-11-07). */
@DisplayName("School ID")
class SchoolIdsTest {

    @Test
    @DisplayName("three digits up to 999, then longer")
    void format() {
        assertThat(SchoolIds.format(1L)).isEqualTo("SCH001");
        assertThat(SchoolIds.format(42L)).isEqualTo("SCH042");
        assertThat(SchoolIds.format(999L)).isEqualTo("SCH999");
        assertThat(SchoolIds.format(1000L)).isEqualTo("SCH1000");
        assertThat(SchoolIds.format(null)).isNull();
    }

    @Test
    @DisplayName("an ID as typed is read back, in any case, with or without the zeros")
    void parse() {
        assertThat(SchoolIds.parse("SCH007")).contains(7L);
        assertThat(SchoolIds.parse(" sch7 ")).contains(7L);
        assertThat(SchoolIds.parse("SCH1000")).contains(1000L);
        assertThat(SchoolIds.parse("Green Valley")).isEmpty();
        assertThat(SchoolIds.parse(null)).isEmpty();
    }
}
