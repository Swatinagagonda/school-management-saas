package com.schoolmanagement.ai.provider;

/**
 * The AI service did not give a usable answer. The message is for the log;
 * people see one of the plain sentences in {@link Kind}.
 */
public class AiProviderException extends RuntimeException {

    public enum Kind {
        /** Too many requests to the service for now. */
        BUSY("The AI service is busy for now. Try again in a few minutes."),
        /** The school's key was not accepted. */
        BAD_KEY("The AI service did not accept the school's key. The school admin can check it under AI in the menu."),
        /** The service declined to write this. */
        REFUSED("The AI service would not write this. Please write it yourself."),
        /** Anything else: no answer or a broken answer. */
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
