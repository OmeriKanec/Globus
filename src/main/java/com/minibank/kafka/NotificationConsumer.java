package com.minibank.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.Producer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.KafkaException;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.errors.WakeupException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutionException;

public class NotificationConsumer {

    private static final Logger log = LoggerFactory.getLogger(NotificationConsumer.class);

    private final Consumer<String, String> consumer;
    private final Producer<String, String> producer;
    private final ObjectMapper mapper;
    private final Set<UUID> processedEventIds = new HashSet<>();
    private volatile boolean running;
    private Thread worker;

    public NotificationConsumer(Consumer<String, String> consumer, Producer<String, String> producer,
                                ObjectMapper mapper) {
        this.consumer = consumer;
        this.producer = producer;
        this.mapper = mapper;
    }

    public void start() {
        running = true;
        worker = Thread.ofPlatform().name("notifications").start(this::consume);
    }

    private void consume() {
        try (consumer) {
            consumer.subscribe(List.of(KafkaConfig.TOPIC));
            while (running) {
                for (var record : consumer.poll(Duration.ofMillis(500))) {
                    try {
                        handle(record);
                    } catch (JsonProcessingException | IllegalArgumentException e) {
                        log.warn("Некорректное сообщение, partition={}, offset={}: {}",
                                record.partition(), record.offset(), e.getMessage());
                        if (!sendToDlq(record)) {
                            consumer.seek(new TopicPartition(record.topic(), record.partition()), record.offset());
                            Thread.sleep(1000);
                            continue;
                        }
                    }
                    consumer.commitSync();
                }
            }
        } catch (WakeupException e) {
            if (running) {
                throw e;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void handle(ConsumerRecord<String, String> record) throws JsonProcessingException {
        TransactionEvent event = mapper.readValue(record.value(), TransactionEvent.class);
        if (event == null) {
            throw new IllegalArgumentException("Пустое событие перевода");
        }
        if (!processedEventIds.add(event.eventId())) {
            log.info("Дубликат пропущен, eventId={}", event.eventId());
            return;
        }
        log.info("Уведомление отправлено, eventId={}", event.eventId());
    }

    private boolean sendToDlq(ConsumerRecord<String, String> record) throws InterruptedException {
        var message = new ProducerRecord<>(KafkaConfig.DLQ, record.key(), record.value());
        try {
            var metadata = producer.send(message).get();
            log.info("Сообщение отправлено в {} offset={} key={}",
                    metadata.topic(), metadata.offset(), record.key());
            return true;
        } catch (ExecutionException | KafkaException e) {
            log.error("Не удалось отправить в DLQ, partition={}, offset={}",
                    record.partition(), record.offset(), e);
            return false;
        }
    }

    public void close() throws InterruptedException {
        running = false;
        consumer.wakeup();
        worker.join();
    }
}
