package io.github.timliiang.common.exception;

// A rule broken by one specific form field, found in the service rather than by @Valid ("current
// password is wrong", "email already in use"). Answered as 400 { field: message }, the same shape
// as a failed @Valid, so the frontend puts the message under that field with no special casing.
public class FieldValidationException extends RuntimeException {

    private final String field;

    public FieldValidationException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
