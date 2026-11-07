package com.schoolmanagement.ai.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import com.schoolmanagement.ai.AiNoticeService;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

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

    /**
     * The notice writer: a draft from a few words, or a translation of the form's title and content.
     *
     * @param idea    what the notice is about (WRITE)
     * @param title   the form's title (TRANSLATE)
     * @param content the form's content (TRANSLATE)
     */
    public record AiNoticeRequest(
            @NotNull AiNoticeService.Mode mode,
            @NotNull AiNoticeService.Language language,
            @Size(max = 1000) String idea,
            @Size(max = 200) String title,
            @Size(max = 5000) String content) {
    }

    /** What fills the notice form. Nothing is saved. */
    public record AiNoticeDraft(String title, String content) {
    }

    /** A remark suggestion for one student in one exam. */
    public record AiRemarkRequest(@NotNull java.util.UUID examId, @NotNull java.util.UUID studentId) {
    }

    /** The suggestion, with the student's first name already put back. Nothing is saved. */
    public record AiRemarkSuggestion(String remark) {
    }

    /** One line of the AI log. No text that was sent or received. */
    public record AiUsageEntry(long id, LocalDate usedOn, String userName, String feature, String provider, String model,
                               int charsSent, int charsReceived, String outcome) {
    }
}
