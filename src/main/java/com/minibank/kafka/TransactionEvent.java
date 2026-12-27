package com.minibank.kafka;

import java.math.BigDecimal;
import java.util.UUID;

public record TransactionEvent(UUID eventId, Long fromAccountId, Long toAccountId, BigDecimal amount) {

    public TransactionEvent {
        if (eventId == null || fromAccountId == null || toAccountId == null
                || amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Некорректное событие перевода");
        }
    }
}
