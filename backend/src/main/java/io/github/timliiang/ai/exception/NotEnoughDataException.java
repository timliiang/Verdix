package io.github.timliiang.ai.exception;

// 422 Unprocessable Content: the request is fine, but the member's list is too thin for this
// feature to say anything real (a "taste roast" of two films is a guess). Checked before any model
// call, so it costs nothing. The message tells them what to do next.
public class NotEnoughDataException extends RuntimeException {
    public NotEnoughDataException(String message) {
        super(message);
    }
}
