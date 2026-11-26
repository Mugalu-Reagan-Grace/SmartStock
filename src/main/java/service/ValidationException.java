package service;

/** A user-correctable business-rule violation. */
public class ValidationException extends RuntimeException {
    public ValidationException(String message) {
        super(message);
    }
}
