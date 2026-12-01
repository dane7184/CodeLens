package com.codelens.ai;

/** A provider failure, classified so callers can decide what to tell the user. */
public class LlmException extends RuntimeException {

    public enum Kind {
        CONFIGURATION("The AI provider is not configured correctly. Contact the administrator."),
        RATE_LIMITED("The AI provider is rate limiting requests. Please try again in a moment."),
        TIMEOUT("The AI provider took too long to respond. Try again, or use a quicker analysis depth."),
        UNAVAILABLE("The AI provider is temporarily unavailable. Please try again."),
        REFUSED("The AI provider declined to analyze this code."),
        INCOMPLETE("The AI response was cut off before it finished. Try a smaller piece of code."),
        INVALID_RESPONSE("The AI provider returned a response that could not be used. Please try again."),
        REJECTED("The AI provider rejected the request.");

        private final String userMessage;

        Kind(String userMessage) {
            this.userMessage = userMessage;
        }

        public String userMessage() {
            return userMessage;
        }
    }

    private final Kind kind;

    public LlmException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public LlmException(Kind kind, String message, Throwable cause) {
        super(message, cause);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }

    /** A message that is safe to show to the end user (no provider internals). */
    public String userMessage() {
        return kind.userMessage();
    }
}
