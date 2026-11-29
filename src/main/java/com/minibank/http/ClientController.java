package com.minibank.http;

import com.minibank.dto.AccountResponse;
import com.minibank.dto.ClientRequest;
import com.minibank.dto.ClientResponse;
import com.minibank.service.ClientService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/clients")
public class ClientController {

    private final ClientService clientService;

    public ClientController(ClientService clientService) {
        this.clientService = clientService;
    }

    @PostMapping
    public ClientResponse registerClient(@RequestBody ClientRequest request) {
        if (request == null || request.name() == null || request.email() == null) {
            throw new IllegalArgumentException("Нужно передать name и email в JSON");
        }
        return ClientResponse.from(clientService.registerClient(request.name(), request.email()));
    }

    @GetMapping("/{clientId}")
    public ClientResponse getClient(@PathVariable("clientId") Long clientId) {
        return ClientResponse.from(clientService.getClient(clientId));
    }

    @GetMapping("/{clientId}/accounts")
    public List<AccountResponse> getClientAccounts(@PathVariable("clientId") Long clientId) {
        return clientService.getClientAccounts(clientId).stream()
                .map(AccountResponse::from)
                .toList();
    }
}
