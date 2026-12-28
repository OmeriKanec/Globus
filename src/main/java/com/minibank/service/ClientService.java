package com.minibank.service;

import com.minibank.entity.Account;
import com.minibank.entity.Client;
import com.minibank.exception.ClientNotFoundException;
import com.minibank.exception.EmailAlreadyExistsException;
import com.minibank.repository.AccountRepository;
import com.minibank.repository.ClientRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ClientService {

    private final ClientRepository clientRepository;

    private final AccountRepository accountRepository;

    public ClientService(ClientRepository clientRepository,
                         AccountRepository accountRepository) {
        this.clientRepository = clientRepository;
        this.accountRepository = accountRepository;
    }

    public Client registerClient(String name, String email) {
        if (name == null || email == null) {
            throw new IllegalArgumentException("Нужно передать name и email");
        }
        if (clientRepository.existsByEmail(email)) {
            throw new EmailAlreadyExistsException(email);
        }

        Client client = new Client();
        client.setName(name);
        client.setEmail(email);
        try {
            return clientRepository.saveAndFlush(client);
        } catch (DataIntegrityViolationException e) {
            if (clientRepository.existsByEmail(email)) {
                throw new EmailAlreadyExistsException(email, e);
            }
            throw e;
        }
    }

    public Client getClient(Long clientId) {
        if (clientId == null) {
            throw new ClientNotFoundException(null);
        }
        return clientRepository.findById(clientId)
                .orElseThrow(() -> new ClientNotFoundException(clientId));
    }

    public List<Client> getClients() {
        return clientRepository.findAll(Sort.by("id"));
    }

    public List<Client> getClientsWithAccounts() {
        return clientRepository.findAllWithAccounts();
    }

    public List<Account> getClientAccounts(Long clientId) {
        getClient(clientId);
        return accountRepository.findByClient_IdOrderById(clientId);
    }
}
