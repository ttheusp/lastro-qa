package com.example.payments.statusprocessor;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

import java.time.Clock;

@SpringBootApplication
public class PaymentStatusProcessorApplication {

    public static final String SETTLEMENT_RESULT_TOPIC = "settlement.result.v1";
    public static final String SETTLEMENT_RESULT_DLQ = "settlement.result.v1.dlq";
    public static final String STATUS_CHANGED_TOPIC = "payments.status-changed.v1";

    public static void main(String[] args) {
        SpringApplication.run(PaymentStatusProcessorApplication.class, args);
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    NewTopic settlementResultDlq() {
        return TopicBuilder.name(SETTLEMENT_RESULT_DLQ).partitions(3).replicas(1).build();
    }

    /** 2 novas tentativas com 1 s de intervalo; depois, o evento vai para a DLQ (mesma partição). */
    @Bean
    DefaultErrorHandler errorHandler(KafkaTemplate<Object, Object> template) {
        var recoverer = new DeadLetterPublishingRecoverer(template,
                (record, ex) -> new org.apache.kafka.common.TopicPartition(SETTLEMENT_RESULT_DLQ, record.partition()));
        return new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, 2));
    }
}
