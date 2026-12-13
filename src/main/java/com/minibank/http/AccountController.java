package com.minibank.http;

import com.minibank.dto.AccountRequest;
import com.minibank.dto.AccountResponse;
import com.minibank.service.AccountService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @PostMapping
    public AccountResponse openAccount(@RequestBody AccountRequest request) {
        if (request == null || request.clientId() == null || request.accountNumber() == null) {
            throw new IllegalArgumentException("Нужно передать clientId и accountNumber в JSON");
        }
        return AccountResponse.from(accountService.openAccount(request.clientId(), request.accountNumber()));
    }

    @GetMapping("/{accountId}")
    public AccountResponse getAccount(@PathVariable("accountId") Long accountId) {
        return AccountResponse.from(accountService.getAccount(accountId));
    }
}
