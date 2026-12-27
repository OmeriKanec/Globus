package com.minibank.exception;



public class EmailAlreadyExistsException extends IllegalStateException {

    public EmailAlreadyExistsException(String email) {
        this(email, null);
    }

    public EmailAlreadyExistsException(String email, Throwable cause) {
        super("Client email already exists: " + email, cause);
    }
}
