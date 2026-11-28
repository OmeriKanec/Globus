package com.minibank.exception;

import com.minibank.entity.Account;

public class AccountNotFoundException extends IllegalArgumentException {

    public AccountNotFoundException(Long accountId) {
        super("Account not found: " + accountId);
    }
}
