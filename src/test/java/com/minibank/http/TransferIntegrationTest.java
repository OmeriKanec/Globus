package com.minibank.http;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minibank.dto.TransferRequest;
import com.minibank.entity.Account;
import com.minibank.entity.Client;
import com.minibank.repository.AccountRepository;
import com.minibank.repository.ClientRepository;
import com.minibank.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.config.location=classpath:/",
        "spring.main.allow-circular-references=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TransferIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    private Long senderId;
    private Long recipientId;

    @BeforeEach
    void prepareDatabase() {
        transactionRepository.deleteAllInBatch();
        accountRepository.deleteAllInBatch();
        clientRepository.deleteAllInBatch();

        Client client = clientRepository.saveAndFlush(new Client(null, "Client", "client@example.com"));
        senderId = createAccount(client, "TEST-SENDER", "1000.00").getId();
        recipientId = createAccount(client, "TEST-RECIPIENT", "100.00").getId();
    }

    @Test
    void shouldCommitBothBalancesAndTransactionRecords() throws Exception {
        transfer(senderId, recipientId, "125.50")
                .andExpect(status().isOk())
                .andExpect(content().string("Перевод выполнен"));

        assertThat(balance(senderId)).isEqualByComparingTo("874.50");
        assertThat(balance(recipientId)).isEqualByComparingTo("225.50");
        assertThat(transactionCount()).isEqualTo(2);
        assertThat(recordedAmount(senderId, "TRANSFER_OUT")).isEqualByComparingTo("-125.50");
        assertThat(recordedAmount(recipientId, "TRANSFER_IN")).isEqualByComparingTo("125.50");
    }

    @Test
    void shouldRollbackDebitAndHistoryWhenRecipientDoesNotExist() throws Exception {
        transfer(senderId, Long.MAX_VALUE, "125.50")
                .andExpect(status().isNotFound());

        assertOriginalBalancesAndEmptyHistory();
    }

    @Test
    void shouldReturnConflictWithoutChangingDatabaseWhenFundsAreInsufficient() throws Exception {
        transfer(senderId, recipientId, "1000.01")
                .andExpect(status().isConflict());

        assertOriginalBalancesAndEmptyHistory();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-10.00"})
    void shouldRejectNonPositiveAmountWithoutChangingDatabase(String amount) throws Exception {
        transfer(senderId, recipientId, amount)
                .andExpect(status().isBadRequest());

        assertOriginalBalancesAndEmptyHistory();
    }

    private Account createAccount(Client client, String number, String balance) {
        Account account = new Account();
        account.setClient(client);
        account.setAccountNumber(number);
        account.setBalance(new BigDecimal(balance));
        return accountRepository.saveAndFlush(account);
    }

    private ResultActions transfer(Long from, Long to, String amount) throws Exception {
        TransferRequest request = new TransferRequest(from, to, new BigDecimal(amount));
        return mockMvc.perform(post("/transfer")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(request)));
    }

    private BigDecimal balance(Long accountId) {
        return jdbcTemplate.queryForObject("select balance from accounts where id = ?",
                BigDecimal.class, accountId);
    }

    private BigDecimal recordedAmount(Long accountId, String type) {
        return jdbcTemplate.queryForObject("select amount from transactions where account_id = ? and type = ?",
                BigDecimal.class, accountId, type);
    }

    private Integer transactionCount() {
        return jdbcTemplate.queryForObject("select count(*) from transactions", Integer.class);
    }

    private void assertOriginalBalancesAndEmptyHistory() {
        assertThat(balance(senderId)).isEqualByComparingTo("1000.00");
        assertThat(balance(recipientId)).isEqualByComparingTo("100.00");
        assertThat(transactionCount()).isZero();
    }
}
