package com.minibank.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;

@ConfigurationProperties(prefix = "minibank")
public record MinibankProperties(BigDecimal largeTransferThreshold) {

    public MinibankProperties {
        if (largeTransferThreshold == null || largeTransferThreshold.signum() <= 0) {
            throw new IllegalArgumentException("minibank.large-transfer-threshold должен быть больше 0");
        }
    }
}
