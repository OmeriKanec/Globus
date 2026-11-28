package com.minibank.exception;

import com.minibank.entity.Client;

public class EmailAlreadyExistsException extends IllegalStateException {

    public EmailAlreadyExistsException(String email, Throwable cause) {
        super("Client email already exists: " + email, cause);
    }
}
