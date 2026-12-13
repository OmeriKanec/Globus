package com.minibank.http;

import com.minibank.dto.TransferRequest;
import com.minibank.service.TransferService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/transfer")
public class TransferController {

    private final TransferService transferService;

    public TransferController(TransferService transferService) {
        this.transferService = transferService;
    }

    @PostMapping(produces = MediaType.TEXT_PLAIN_VALUE)
    public String transfer(@RequestBody TransferRequest request) {
        if (request == null || request.fromAccountId() == null
                || request.toAccountId() == null || request.amount() == null) {
            throw new IllegalArgumentException("Нужно передать fromAccountId, toAccountId и amount в JSON");
        }
        transferService.transfer(request.fromAccountId(), request.toAccountId(), request.amount());
        return "Перевод выполнен";
    }
}
