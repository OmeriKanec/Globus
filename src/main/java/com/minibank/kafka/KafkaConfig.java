package com.minibank.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.Producer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

@Configuration
@ConditionalOnProperty(name = "minibank.kafka.enabled", matchIfMissing = true)
public class KafkaConfig {

    public static final String TOPIC = "transaction-events";
    public static final String DLQ = "transaction-events-dlq";

    @Bean
    Producer<String, String> kafkaProducer(@Value("${minibank.kafka.bootstrap-servers}") String servers) {
        return new KafkaProducer<>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, servers,
                ProducerConfig.ACKS_CONFIG, "all",
                ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true,
                ProducerConfig.MAX_BLOCK_MS_CONFIG, 5000
        ), new StringSerializer(), new StringSerializer());
    }

    @Bean
    TransactionEventProducer transactionEventProducer(Producer<String, String> producer, ObjectMapper mapper) {
        return new TransactionEventProducer(producer, mapper);
    }

    @Bean(initMethod = "start", destroyMethod = "close")
    NotificationConsumer notificationConsumer(@Value("${minibank.kafka.bootstrap-servers}") String servers,
                                              @Value("${minibank.kafka.group-id}") String groupId,
                                              Producer<String, String> producer, ObjectMapper mapper) {
        KafkaConsumer<String, String> consumer = new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, servers,
                ConsumerConfig.GROUP_ID_CONFIG, groupId,
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false,
                ConsumerConfig.MAX_POLL_RECORDS_CONFIG, 1
        ), new StringDeserializer(), new StringDeserializer());
        return new NotificationConsumer(consumer, producer, mapper);
    }
}
