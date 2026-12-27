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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private ClientRepository clientRepository;

    @InjectMocks
    private AccountService accountService;

    @AfterEach
    void verifyOnlyExpectedRepositoryCalls() {
        verifyNoMoreInteractions(accountRepository, transactionRepository, clientRepository);
    }

    @Test
    void shouldRejectOpeningAccountForMissingClient() {
        when(clientRepository.findById(10L)).thenReturn(Optional.empty());

        assertThrows(ClientNotFoundException.class,
                () -> accountService.openAccount(10L, "ACC-NEW"));

        verify(clientRepository).findById(10L);
    }

    @Test
    void shouldOpenZeroBalanceAccountAndLinkItToClient() {
        Client client = new Client(10L, "Client", "client@example.com");
        when(clientRepository.findById(10L)).thenReturn(Optional.of(client));
        when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Account account = accountService.openAccount(10L, "ACC-NEW");

        assertThat(account.getClient()).isSameAs(client);
        assertThat(account.getAccountNumber()).isEqualTo("ACC-NEW");
        assertThat(account.getBalance()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(client.getAccounts()).containsExactly(account);
        verify(clientRepository).findById(10L);
        verify(accountRepository).save(account);
    }

    @Test
    void shouldDebitAccountAndRecordOutgoingTransaction() {
        Account account = accountWithBalance("1000.00");
        when(accountRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(account));

        accountService.debitForTransfer(1L, new BigDecimal("250.00"));

        assertThat(account.getBalance()).isEqualByComparingTo("750.00");
        ArgumentCaptor<Transaction> transaction = ArgumentCaptor.forClass(Transaction.class);
        verify(accountRepository).findByIdForUpdate(1L);
        verify(transactionRepository).save(transaction.capture());
        assertThat(transaction.getValue().getAccount()).isSameAs(account);
        assertThat(transaction.getValue().getAmount()).isEqualByComparingTo("-250.00");
        assertThat(transaction.getValue().getType()).isEqualTo("TRANSFER_OUT");
        assertThat(transaction.getValue().getTimestamp()).isNotNull();
    }

    @Test
    void shouldPreserveBalanceAndHistoryWhenFundsAreInsufficient() {
        Account account = accountWithBalance("100.00");
        when(accountRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(account));

        assertThrows(InsufficientFundsException.class,
                () -> accountService.debitForTransfer(1L, new BigDecimal("100.01")));

        assertThat(account.getBalance()).isEqualByComparingTo("100.00");
        verify(accountRepository).findByIdForUpdate(1L);
    }

    @Test
    void shouldRejectDebitForMissingAccount() {
        when(accountRepository.findByIdForUpdate(1L)).thenReturn(Optional.empty());

        assertThrows(AccountNotFoundException.class,
                () -> accountService.debitForTransfer(1L, new BigDecimal("10.00")));

        verify(accountRepository).findByIdForUpdate(1L);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"0", "-1"})
    void shouldRejectInvalidDebitAmountBeforeAccessingRepositories(String value) {
        BigDecimal amount = value == null ? null : new BigDecimal(value);

        assertThrows(IllegalArgumentException.class,
                () -> accountService.debitForTransfer(1L, amount));
    }

    private Account accountWithBalance(String balance) {
        Account account = new Account();
        account.setId(1L);
        account.setAccountNumber("ACC-1");
        account.setBalance(new BigDecimal(balance));
        return account;
    }
}
