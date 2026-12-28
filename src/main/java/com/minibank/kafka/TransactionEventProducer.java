package com.minibank.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.producer.Producer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

public class TransactionEventProducer {

    private static final Logger log = LoggerFactory.getLogger(TransactionEventProducer.class);

    private final Producer<String, String> producer;
    private final ObjectMapper mapper;

    public TransactionEventProducer(Producer<String, String> producer, ObjectMapper mapper) {
        this.producer = producer;
        this.mapper = mapper;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publish(TransactionEvent event) {
        try {
            String json = mapper.writeValueAsString(event);
            var record = new ProducerRecord<>(KafkaConfig.TOPIC, event.eventId().toString(), json);
            producer.send(record, (metadata, exception) -> {
                if (exception != null) {
                    log.error("Ошибка доставки события в Kafka, topic={}, eventId={}",
                            record.topic(), event.eventId(), exception);
                }
            });
        } catch (JsonProcessingException | RuntimeException e) {
            log.error("Ошибка отправки события eventId={}", event.eventId(), e);
        }
    }
}
