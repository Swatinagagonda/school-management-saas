package com.schoolmanagement.ai.provider;

/**
 * The AI service did not give a usable answer. The message is for the log;
 * people see one of the plain sentences in {@link Kind}.
 */
public class AiProviderException extends RuntimeException {

    public enum Kind {
        /** Too many requests to the service for now (a free tier's allowance, say). */
        BUSY("The AI service is busy or its free allowance is used up for now. Try again in a few minutes."),
        /** The service declined to write this. */
        REFUSED("The AI service would not write this. Please write it yourself."),
        /** Anything else: no answer, a broken answer, a wrong key. */
        FAILED("The AI service did not answer. Try again in a minute.");

        private final String message;

        Kind(String message) {
            this.message = message;
        }

        public String message() {
            return message;
        }
    }

    private final Kind kind;

    public AiProviderException(Kind kind, String detail, Throwable cause) {
        super(detail, cause);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}
