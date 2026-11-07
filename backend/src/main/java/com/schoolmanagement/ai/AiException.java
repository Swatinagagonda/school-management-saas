package com.schoolmanagement.ai;

import com.schoolmanagement.common.error.ApiException;
import com.schoolmanagement.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** Why the AI could not help this time, in a sentence a teacher can act on. */
public class AiException extends ApiException {

    private AiException(HttpStatus status, ErrorCode code, String message) {
        super(status, code, message);
    }

    static AiException switchedOff() {
        return new AiException(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCode.AI_UNAVAILABLE,
                "The AI assistant is switched off for this school. The admin or the principal can switch it on in Settings › AI.");
    }

    static AiException limitReached(int limit) {
        return new AiException(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCode.AI_UNAVAILABLE,
                "This month's %d AI requests are used up. The admin or the principal can raise the limit in Settings › AI."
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
