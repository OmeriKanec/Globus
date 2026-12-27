package com.minibank.service;

import com.minibank.entity.Account;
import com.minibank.entity.Client;
import com.minibank.entity.Transaction;
import com.minibank.exception.AccountNotFoundException;
import com.minibank.exception.ClientNotFoundException;
import com.minibank.exception.InsufficientFundsException;
import com.minibank.repository.AccountRepository;
import com.minibank.repository.ClientRepository;
import com.minibank.repository.TransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class AccountService {

    private final AccountRepository accountRepository;

    private final TransactionRepository transactionRepository;

    private final ClientRepository clientRepository;

    public AccountService(AccountRepository accountRepository,
                          TransactionRepository transactionRepository,
                          ClientRepository clientRepository) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.clientRepository = clientRepository;
    }

    @Transactional
    public Account openAccount(Long clientId, String accountNumber) {
        if (accountNumber == null) {
            throw new IllegalArgumentException("Нужно передать accountNumber");
        }
        Client client = getClient(clientId);
        Account account = new Account();
        account.setAccountNumber(accountNumber);
        client.addAccount(account);
        return accountRepository.save(account);
    }

    public Account getAccount(Long accountId) {
        if (accountId == null) {
            throw new AccountNotFoundException(null);
        }
        return accountRepository.findById(accountId)
                .orElseThrow(() -> new AccountNotFoundException(accountId));
    }

    public List<Account> getAccountsByClientId(Long clientId) {
        return accountRepository.findByClient_IdOrderById(clientId);
    }

    @Transactional
    public void removeAccount(Long clientId, Long accountId) {
        Client client = getClient(clientId);
        Account account = getAccountForUpdate(accountId);
        if (!client.getId().equals(account.getClient().getId())) {
            throw new IllegalArgumentException("Счёт не принадлежит указанному клиенту");
        }
        client.removeAccount(account);
    }

    @Transactional
    public void deposit(Long accountId, BigDecimal amount) {
        checkAmount(amount);
        Account account = getAccountForUpdate(accountId);
        account.setBalance(account.getBalance().add(amount));
        recordTransaction(account, amount, "DEPOSIT");
    }

    @Transactional
    public void debitForTransfer(Long accountId, BigDecimal amount) {
        checkAmount(amount);
        Account account = getAccountForUpdate(accountId);
        if (account.getBalance().compareTo(amount) < 0) {
            throw new InsufficientFundsException(accountId);
        }
        account.setBalance(account.getBalance().subtract(amount));
        recordTransaction(account, amount.negate(), "TRANSFER_OUT");
    }

    @Transactional
    public void creditForTransfer(Long accountId, BigDecimal amount) {
        checkAmount(amount);
        Account account = getAccountForUpdate(accountId);
        account.setBalance(account.getBalance().add(amount));
        recordTransaction(account, amount, "TRANSFER_IN");
    }

    private Client getClient(Long clientId) {
        if (clientId == null) {
            throw new ClientNotFoundException(null);
        }
        return clientRepository.findById(clientId)
                .orElseThrow(() -> new ClientNotFoundException(clientId));
    }

    private Account getAccountForUpdate(Long accountId) {
        if (accountId == null) {
            throw new AccountNotFoundException(null);
        }
        return accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new AccountNotFoundException(accountId));
    }

    private void recordTransaction(Account account, BigDecimal amount, String type) {
        Transaction transaction = new Transaction();
        transaction.setAccount(account);
        transaction.setAmount(amount);
        transaction.setType(type);
        transactionRepository.save(transaction);
    }

    private void checkAmount(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Сумма должна быть больше 0");
        }
    }
}
