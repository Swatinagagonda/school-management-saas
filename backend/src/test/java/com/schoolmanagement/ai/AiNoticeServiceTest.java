package com.schoolmanagement.ai;

import com.schoolmanagement.ai.dto.AiDtos.AiNoticeDraft;
import com.schoolmanagement.ai.dto.AiDtos.AiNoticeRequest;
import com.schoolmanagement.common.error.BusinessRuleException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The notice writer's own rules, without any AI. */
@DisplayName("AI notice writer")
class AiNoticeServiceTest {

    private final AiNoticeService writer = new AiNoticeService(null);

    @Test
    @DisplayName("the first line is the title, the rest the notice; a Title: label and markdown are dropped")
    void parse() {
        assertThat(AiNoticeService.parse("**Title: School closed on Friday**\n\nDear parents,\nthe school is closed."))
                .isEqualTo(new AiNoticeDraft("School closed on Friday", "Dear parents,\nthe school is closed."));
        assertThat(AiNoticeService.parse("शीर्षक: विद्यालय बंद\n\nप्रिय अभिभावकगण"))
                .isEqualTo(new AiNoticeDraft("विद्यालय बंद", "प्रिय अभिभावकगण"));
    }

    @Test
    @DisplayName("one line only: it all goes in the content, the title is left to the person")
    void oneLine() {
        assertThat(AiNoticeService.parse("School closed on Friday.")).isEqualTo(new AiNoticeDraft("", "School closed on Friday."));
    }

    @Test
    @DisplayName("a draft needs an idea, a translation needs the notice; nothing is asked of the AI without them")
    void needsText() {
        assertThatThrownBy(() -> writer.draft(new AiNoticeRequest(AiNoticeService.Mode.WRITE, AiNoticeService.Language.KANNADA, " ", null, null)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> writer.draft(new AiNoticeRequest(AiNoticeService.Mode.TRANSLATE, AiNoticeService.Language.HINDI, null, "Holiday", "")))
                .isInstanceOf(BusinessRuleException.class);
    }
}
