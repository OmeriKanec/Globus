package com.minibank.exception;

import com.minibank.entity.Client;

public class ClientNotFoundException extends IllegalArgumentException {

    public ClientNotFoundException(Long clientId) {
        super("Client not found: " + clientId);
    }
}
