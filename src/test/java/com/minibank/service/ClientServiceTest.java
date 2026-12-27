package com.minibank.service;

import com.minibank.entity.Account;
import com.minibank.entity.Client;
import com.minibank.exception.ClientNotFoundException;
import com.minibank.exception.EmailAlreadyExistsException;
import com.minibank.repository.AccountRepository;
import com.minibank.repository.ClientRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClientServiceTest {

    @Mock
    private ClientRepository clientRepository;

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private AccountService accountService;

    @InjectMocks
    private ClientService clientService;

    @AfterEach
    void shouldNeverCallAccountServiceOrMakeUnexpectedCalls() {
        verifyNoInteractions(accountService);
        verifyNoMoreInteractions(clientRepository, accountRepository, accountService);
    }

    @Test
    void shouldReadClientAccountsDirectlyFromAccountRepository() {
        Client client = new Client(10L, "Client", "client@example.com");
        List<Account> accounts = List.of(new Account());
        when(clientRepository.findById(10L)).thenReturn(Optional.of(client));
        when(accountRepository.findByClient_IdOrderById(10L)).thenReturn(accounts);

        assertThat(clientService.getClientAccounts(10L)).isSameAs(accounts);

        verify(clientRepository).findById(10L);
        verify(accountRepository).findByClient_IdOrderById(10L);
    }

    @Test
    void shouldNotLookForAccountsWhenClientDoesNotExist() {
        when(clientRepository.findById(10L)).thenReturn(Optional.empty());

        assertThrows(ClientNotFoundException.class,
                () -> clientService.getClientAccounts(10L));

        verify(clientRepository).findById(10L);
    }

    @Test
    void shouldRejectRegistrationWithExistingEmail() {
        when(clientRepository.existsByEmail("client@example.com")).thenReturn(true);

        assertThrows(EmailAlreadyExistsException.class,
                () -> clientService.registerClient("Client", "client@example.com"));

        verify(clientRepository).existsByEmail("client@example.com");
    }

    @Test
    void shouldRegisterClientWithUnusedEmail() {
        when(clientRepository.existsByEmail("client@example.com")).thenReturn(false);
        when(clientRepository.saveAndFlush(any(Client.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Client result = clientService.registerClient("Client", "client@example.com");

        ArgumentCaptor<Client> client = ArgumentCaptor.forClass(Client.class);
        verify(clientRepository).existsByEmail("client@example.com");
        verify(clientRepository).saveAndFlush(client.capture());
        assertThat(result).isSameAs(client.getValue());
        assertThat(result.getName()).isEqualTo("Client");
        assertThat(result.getEmail()).isEqualTo("client@example.com");
    }

    @Test
    void shouldUseJoinFetchRepositoryMethodForClientsWithAccounts() {
        List<Client> clients = List.of(new Client(10L, "Client", "client@example.com"));
        when(clientRepository.findAllWithAccounts()).thenReturn(clients);

        assertThat(clientService.getClientsWithAccounts()).isSameAs(clients);

        verify(clientRepository).findAllWithAccounts();
    }
}
