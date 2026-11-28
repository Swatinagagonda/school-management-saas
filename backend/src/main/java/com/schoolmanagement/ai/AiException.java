package com.schoolmanagement.ai;

import com.schoolmanagement.common.error.ApiException;
import com.schoolmanagement.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** Why the AI could not help this time, in a sentence the person can act on. */
public class AiException extends ApiException {

    private AiException(HttpStatus status, ErrorCode code, String message) {
        super(status, code, message);
    }

    static AiException notInPlan() {
        return new AiException(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCode.AI_UNAVAILABLE,
                "AI is not part of this school's plan. It comes with the Standard and Premium plans.");
    }

    static AiException switchedOff() {
        return new AiException(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCode.AI_UNAVAILABLE,
                "AI is switched off for this school. The school admin can switch it on under AI in the menu.");
    }

    static AiException studentHelperOff() {
        return new AiException(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCode.AI_UNAVAILABLE,
                "The study helper is switched off by your school.");
    }

    static AiException studentDailyLimit(int perDay) {
        return new AiException(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCode.AI_UNAVAILABLE,
                "You have asked %d questions today. Try again tomorrow.".formatted(perDay));
    }

    static AiException busy() {
        return new AiException(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.AI_UNAVAILABLE,
                "Many people in your school are using AI right now. Try again in a minute.");
    }

    static AiException limitReached(int limit) {
        return new AiException(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCode.AI_UNAVAILABLE,
                "This month's %d AI requests are used up. The school admin can raise the limit under AI in the menu."
                        .formatted(limit));
    }

    static AiException blocked(String message) {
        return new AiException(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCode.AI_BLOCKED, message);
    }

    static AiException refused(String message) {
        return new AiException(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCode.AI_UNAVAILABLE, message);
    }

    static AiException serviceDown(String message) {
        return new AiException(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.AI_UNAVAILABLE, message);
    }
}
