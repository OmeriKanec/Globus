package com.minibank.demo;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minibank.kafka.KafkaConfig;
import com.minibank.kafka.TransactionEvent;
import com.minibank.kafka.TransactionEventProducer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.Producer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

public class KafkaDemo {

    private static final Logger log = LoggerFactory.getLogger(KafkaDemo.class);

    private final TransactionEventProducer eventProducer;
    private final Producer<String, String> producer;
    private final ObjectMapper mapper;
    private final String servers;
    private final String groupId;

    public KafkaDemo(TransactionEventProducer eventProducer, Producer<String, String> producer,
                     ObjectMapper mapper, @Value("${minibank.kafka.bootstrap-servers}") String servers,
                     @Value("${minibank.kafka.group-id}") String groupId) {
        this.eventProducer = eventProducer;
        this.producer = producer;
        this.mapper = mapper;
        this.servers = servers;
        this.groupId = groupId;
    }

    public static void main(String[] args) throws Exception {
        try (var context = new SpringApplicationBuilder(
                KafkaConfig.class, JacksonAutoConfiguration.class, KafkaDemo.class)
                .web(WebApplicationType.NONE)
                .properties("logging.charset.console=UTF-8", "logging.level.org.apache.kafka=WARN")
                .run(args)) {
            context.getBean(KafkaDemo.class).run();
        }
    }

    private void run() throws Exception {
        TransactionEvent first = new TransactionEvent(UUID.randomUUID(), 1L, 2L, new BigDecimal("100.00"));
        log.info("Отправляем одно событие дважды, eventId={}", first.eventId());
        eventProducer.publish(first);
        eventProducer.publish(first);

        String badKey = UUID.randomUUID().toString();
        send(badKey, "broken-json");

        TransactionEvent next = new TransactionEvent(UUID.randomUUID(), 1L, 2L, new BigDecimal("25.00"));
        RecordMetadata last = send(next.eventId().toString(), mapper.writeValueAsString(next));
        waitForResult(badKey, last);
    }

    private RecordMetadata send(String key, String value) throws Exception {
        var record = new ProducerRecord<>(KafkaConfig.TOPIC, key, value);
        var metadata = producer.send(record).get(10, TimeUnit.SECONDS);
        log.info("Отправлено в {} offset={} key={} value={}", metadata.topic(), metadata.offset(), key, value);
        return metadata;
    }

    private void waitForResult(String badKey, RecordMetadata last) throws InterruptedException {
        try (var reader = new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, servers,
                ConsumerConfig.GROUP_ID_CONFIG, groupId,
                ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false
        ), new StringDeserializer(), new StringDeserializer())) {
            long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
            var partitions = reader.partitionsFor(KafkaConfig.DLQ);
            while (partitions.isEmpty() && System.nanoTime() < deadline) {
                Thread.sleep(200);
                partitions = reader.partitionsFor(KafkaConfig.DLQ);
            }
            if (partitions.isEmpty()) {
                throw new IllegalStateException("Нет доступных партиций " + KafkaConfig.DLQ);
            }
            reader.assign(partitions.stream()
                    .map(p -> new TopicPartition(p.topic(), p.partition()))
                    .toList());
            reader.seekToBeginning(reader.assignment());

            var lastPartition = new TopicPartition(last.topic(), last.partition());
            boolean found = false;
            while (System.nanoTime() < deadline) {
                for (var record : reader.poll(Duration.ofMillis(500))) {
                    if (badKey.equals(record.key()) && "broken-json".equals(record.value())) {
                        log.info("Прочитано из {} offset={} key={} value={}",
                                record.topic(), record.offset(), record.key(), record.value());
                        found = true;
                    }
                }
                if (found) {
                    var committed = reader.committed(Set.of(lastPartition)).get(lastPartition);
                    if (committed != null && committed.offset() > last.offset()) {
                        log.info("После битого сообщения обработано событие с offset={}", last.offset());
                        return;
                    }
                }
            }
            throw new IllegalStateException(found
                    ? "Consumer не подтвердил обработку следующего события"
                    : "Битое сообщение не найдено в DLQ");
        }
    }
}
