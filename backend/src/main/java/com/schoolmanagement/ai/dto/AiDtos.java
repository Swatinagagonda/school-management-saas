package com.schoolmanagement.ai.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/** What the AI screens send and receive. */
public final class AiDtos {

    private AiDtos() {
    }

    /**
     * Whether the AI buttons should show for this school, and how much is left.
     *
     * @param provider      simulated, gemini or anthropic
     * @param providerLabel the provider in words, for Settings
     * @param external      whether text leaves this computer
     */
    public record AiStatus(boolean enabled, int usedThisMonth, int monthlyLimit, String provider,
                           String providerLabel, boolean external) {

        public int remaining() {
            return Math.max(0, monthlyLimit - usedThisMonth);
        }
    }

    /** Settings › AI: the switch and the monthly limit. */
    public record AiSettingsRequest(
            @NotNull Boolean enabled,
            @NotNull @Min(0) @Max(100000) Integer monthlyLimit) {
    }

    /** One line of the AI log. No text that was sent or received. */
    public record AiUsageEntry(long id, LocalDate usedOn, String userName, String feature, String provider, String model,
                               int charsSent, int charsReceived, String outcome) {
    }
}
