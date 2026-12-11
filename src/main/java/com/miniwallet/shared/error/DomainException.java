package com.miniwallet.shared.error;

/**
 * Base class for expected business-rule failures. It carries an {@link ErrorCode} so the web
 * layer can turn it into an HTTP response without the domain knowing anything about HTTP.
 */
public abstract class DomainException extends RuntimeException {

    private final ErrorCode code;

    protected DomainException(ErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public ErrorCode code() {
        return code;
    }
}
