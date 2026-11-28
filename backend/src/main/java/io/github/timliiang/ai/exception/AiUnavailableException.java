package io.github.timliiang.ai.exception;

// 503: no AI vendor is configured, or the vendor didn't answer (timeout, outage, bad key). Not the
// member's fault, and worth retrying later. The real cause is logged where it is thrown, never sent.
public class AiUnavailableException extends RuntimeException {
    public AiUnavailableException(String message) {
        super(message);
    }

    public AiUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
