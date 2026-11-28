package com.schoolmanagement.ai;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** At most ten AI requests at once per school (owner, 2026-11-28). */
@DisplayName("AI requests at once, per school")
class AiConcurrencyGateTest {

    @Test
    @DisplayName("ten at once, the eleventh waits its turn; another school is not affected; a finished one frees a place")
    void tenAtOnce() {
        AiConcurrencyGate gate = new AiConcurrencyGate();
        for (int i = 0; i < AiConcurrencyGate.PER_SCHOOL; i++) {
            assertThat(gate.tryEnter(1L)).isTrue();
        }
        assertThat(gate.tryEnter(1L)).isFalse();
        assertThat(gate.tryEnter(2L)).as("another school").isTrue();
        gate.leave(1L);
        assertThat(gate.tryEnter(1L)).isTrue();
    }
}
