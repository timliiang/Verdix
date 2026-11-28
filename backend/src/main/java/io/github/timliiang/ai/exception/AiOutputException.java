package io.github.timliiang.ai.exception;

// 502: the model answered, but twice gave something we couldn't use (not valid JSON of the right
// shape, or it named a film that wasn't in what we sent it). The raw answer is never returned:
// it's unvalidated and may claim things we didn't give it.
public class AiOutputException extends RuntimeException {
    public AiOutputException(String message) {
        super(message);
    }
}
