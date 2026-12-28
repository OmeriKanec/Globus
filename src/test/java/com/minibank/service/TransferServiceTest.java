package com.minibank.service;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.minibank.config.MinibankProperties;
import com.minibank.exception.AccountNotFoundException;
import com.minibank.exception.InsufficientFundsException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

    @Mock
    private AccountService accountService;

    @Mock
    private ApplicationEventPublisher events;

    private TransferService transferService;
    private Logger logger;
    private Level previousLevel;
    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void setUp() {
        transferService = new TransferService(accountService,
                new MinibankProperties(new BigDecimal("1000.00")), events);
        logger = (Logger) LoggerFactory.getLogger(TransferService.class);
        previousLevel = logger.getLevel();
        logger.setLevel(Level.INFO);
        appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(appender);
        appender.stop();
        logger.setLevel(previousLevel);
        verifyNoMoreInteractions(accountService);
    }

    @Test
    void shouldDebitSenderBeforeCreditingRecipient() {
        BigDecimal amount = new BigDecimal("100.00");

        transferService.transfer(1L, 2L, amount);

        InOrder order = inOrder(accountService);
        order.verify(accountService).debitForTransfer(1L, amount);
        order.verify(accountService).creditForTransfer(2L, amount);
        assertThat(appender.list).isEmpty();
    }

    @Test
    void shouldNotCreditRecipientWhenFundsAreInsufficient() {
        BigDecimal amount = new BigDecimal("100.00");
        InsufficientFundsException failure = new InsufficientFundsException(1L);
        doThrow(failure).when(accountService).debitForTransfer(1L, amount);

        assertThat(assertThrows(InsufficientFundsException.class,
                () -> transferService.transfer(1L, 2L, amount))).isSameAs(failure);

        verify(accountService).debitForTransfer(1L, amount);
        assertThat(appender.list).isEmpty();
    }

    @Test
    void shouldPropagateMissingRecipientErrorAfterDebit() {
        BigDecimal amount = new BigDecimal("100.00");
        AccountNotFoundException failure = new AccountNotFoundException(2L);
        doThrow(failure).when(accountService).creditForTransfer(2L, amount);

        assertThat(assertThrows(AccountNotFoundException.class,
                () -> transferService.transfer(1L, 2L, amount))).isSameAs(failure);

        InOrder order = inOrder(accountService);
        order.verify(accountService).debitForTransfer(1L, amount);
        order.verify(accountService).creditForTransfer(2L, amount);
        assertThat(appender.list).isEmpty();
    }

    @Test
    void shouldNotCreditRecipientWhenSenderDoesNotExist() {
        BigDecimal amount = new BigDecimal("100.00");
        doThrow(new AccountNotFoundException(1L)).when(accountService).debitForTransfer(1L, amount);

        assertThrows(AccountNotFoundException.class,
                () -> transferService.transfer(1L, 2L, amount));

        verify(accountService).debitForTransfer(1L, amount);
    }

    @ParameterizedTest
    @CsvSource({"999.99, false", "1000.00, true", "1000.01, true"})
    void shouldUseConfiguredLargeTransferThreshold(String value, boolean largeTransfer) {
        BigDecimal amount = new BigDecimal(value);

        transferService.transfer(1L, 2L, amount);

        verify(accountService).debitForTransfer(1L, amount);
        verify(accountService).creditForTransfer(2L, amount);
        assertThat(appender.list).hasSize(largeTransfer ? 1 : 0);
        if (largeTransfer) {
            assertThat(appender.list.getFirst().getFormattedMessage())
                    .contains("Крупный перевод", "порог 1000.00", value);
        }
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"0", "-1"})
    void shouldRejectInvalidAmountBeforeCallingAccountService(String value) {
        BigDecimal amount = value == null ? null : new BigDecimal(value);

        assertThrows(IllegalArgumentException.class,
                () -> transferService.transfer(1L, 2L, amount));

        assertThat(appender.list).isEmpty();
    }
}
