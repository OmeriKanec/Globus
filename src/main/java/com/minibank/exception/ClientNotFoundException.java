package com.minibank.exception;


public class ClientNotFoundException extends IllegalArgumentException {

    public ClientNotFoundException(Long clientId) {
        super("Client not found: " + clientId);
    }
}
