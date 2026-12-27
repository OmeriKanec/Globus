package com.minibank.service;

import com.minibank.config.MinibankProperties;
import com.minibank.kafka.TransactionEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class TransferService {

    private static final Logger log = LoggerFactory.getLogger(TransferService.class);

    private final AccountService accountService;
    private final MinibankProperties minibankProperties;
    private final ApplicationEventPublisher events;

    public TransferService(AccountService accountService, MinibankProperties minibankProperties,
                           ApplicationEventPublisher events) {
        this.accountService = accountService;
        this.minibankProperties = minibankProperties;
        this.events = events;
    }

    @Transactional
    public void transfer(Long fromAccountId, Long toAccountId, BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Сумма должна быть больше 0");
        }
        accountService.debitForTransfer(fromAccountId, amount);
        accountService.creditForTransfer(toAccountId, amount);

        if (amount.compareTo(minibankProperties.largeTransferThreshold()) >= 0) {
            log.info("Крупный перевод: со счёта {} на счёт {}, сумма {}, порог {}",
                    fromAccountId, toAccountId, amount, minibankProperties.largeTransferThreshold());
        }
        events.publishEvent(new TransactionEvent(UUID.randomUUID(), fromAccountId, toAccountId, amount));
    }
}
