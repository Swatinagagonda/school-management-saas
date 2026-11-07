package com.schoolmanagement.ai;

import com.schoolmanagement.ai.dto.AiDtos.AiNoticeDraft;
import com.schoolmanagement.ai.dto.AiDtos.AiNoticeRequest;
import com.schoolmanagement.ai.provider.AiRequest;
import com.schoolmanagement.common.error.BusinessRuleException;
import org.springframework.stereotype.Service;

/**
 * The notice writer (owner, 2026-11-07): a draft from a few words, or a
 * translation of what is in the form, in English, Kannada or Hindi. Only
 * the notice's own wording goes -- no student data -- and the answer only
 * fills the form; the person saves and publishes it themselves.
 */
@Service
public class AiNoticeService {

    public enum Mode { WRITE, TRANSLATE }

    public enum Language {
        ENGLISH("English"),
        KANNADA("Kannada, in Kannada script"),
        HINDI("Hindi, in Devanagari script");

        private final String forPrompt;

        Language(String forPrompt) {
            this.forPrompt = forPrompt;
        }
    }

    private static final int TITLE_MAX = 200;

    private final AiService ai;

    public AiNoticeService(AiService ai) {
        this.ai = ai;
    }

    public AiNoticeDraft draft(AiNoticeRequest request) {
        AiRequest prompt = switch (request.mode()) {
            case WRITE -> write(request);
            case TRANSLATE -> translate(request);
        };
        return parse(ai.complete(AiFeature.NOTICE, prompt));
    }

    private static AiRequest write(AiNoticeRequest request) {
        if (request.idea() == null || request.idea().isBlank()) {
            throw new BusinessRuleException("Write a few words about what the notice should say.");
        }
        String system = """
                You write short notices for a school in India, read by parents, students and staff, often on a phone.
                Write in %s. Use simple, polite, warm words. At most 120 words.
                Keep every date, time, amount and place exactly as given. Never add dates, fees, names, phone numbers
                or any detail that was not given.
                Answer with the title on the first line, then one empty line, then the notice.
                No markdown, no quotation marks, no signature.""".formatted(request.language().forPrompt);
        return new AiRequest(system, "What the notice is about:\n" + request.idea().trim(), false, 700,
                SAMPLES[request.language().ordinal()]);
    }

    private static AiRequest translate(AiNoticeRequest request) {
        if (request.content() == null || request.content().isBlank()) {
            throw new BusinessRuleException("Write the notice first, then translate it.");
        }
        String system = """
                You translate a school notice into %s.
                Keep the meaning and every date, time, number and place exactly. Use natural, simple words a parent can read.
                Answer with the translated title on the first line, then one empty line, then the translated notice.
                Nothing else: no markdown, no notes.""".formatted(request.language().forPrompt);
        String title = request.title() == null ? "" : request.title().trim();
        return new AiRequest(system, "Title: " + title + "\n\n" + request.content().trim(), false, 900,
                SAMPLES[request.language().ordinal()]);
    }

    /** The first line is the title; the rest is the notice. Package-private for the tests. */
    static AiNoticeDraft parse(String text) {
        String cleaned = text.replace("\r\n", "\n").trim();
        int newline = cleaned.indexOf('\n');
        String first = newline < 0 ? cleaned : cleaned.substring(0, newline);
        String rest = newline < 0 ? "" : cleaned.substring(newline + 1).trim();
        String title = first.replaceAll("^[#*\\s]+|[*\\s]+$", "")
                .replaceFirst("(?i)^(title|शीर्षक|ಶೀರ್ಷಿಕೆ)\\s*[:：]\\s*", "")
                .trim();
        if (rest.isEmpty()) {
            return new AiNoticeDraft("", cleaned);
        }
        if (title.length() > TITLE_MAX) {
            title = title.substring(0, TITLE_MAX).trim();
        }
        return new AiNoticeDraft(title, rest);
    }

    /** What the simulated provider answers, one per language, so the screens can be tried for free. */
    private static final String[] SAMPLES = {
            """
            School closed on Friday

            Dear parents, the school will stay closed on Friday for the festival. Classes start again on Monday at the usual time. Thank you.""",
            """
            ಶುಕ್ರವಾರ ಶಾಲೆಗೆ ರಜೆ

            ಆತ್ಮೀಯ ಪೋಷಕರೇ, ಹಬ್ಬದ ಪ್ರಯುಕ್ತ ಶುಕ್ರವಾರ ಶಾಲೆಗೆ ರಜೆ ಇರುತ್ತದೆ. ಸೋಮವಾರದಿಂದ ಎಂದಿನ ಸಮಯಕ್ಕೆ ತರಗತಿಗಳು ಆರಂಭವಾಗುತ್ತವೆ. ಧನ್ಯವಾದಗಳು.""",
            """
            शुक्रवार को विद्यालय बंद रहेगा

            प्रिय अभिभावकगण, त्योहार के कारण शुक्रवार को विद्यालय बंद रहेगा। सोमवार से कक्षाएँ सामान्य समय पर शुरू होंगी। धन्यवाद।""",
    };
}
