package com.example.payments.initiation;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.config.TopicBuilder;

import java.time.Clock;

@SpringBootApplication
public class PaymentInitiationApplication {

    public static final String STATUS_CHANGED_TOPIC = "payments.status-changed.v1";

    public static void main(String[] args) {
        SpringApplication.run(PaymentInitiationApplication.class, args);
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    NewTopic paymentStatusChangedTopic() {
        return TopicBuilder.name(STATUS_CHANGED_TOPIC).partitions(3).replicas(1).build();
    }
}
