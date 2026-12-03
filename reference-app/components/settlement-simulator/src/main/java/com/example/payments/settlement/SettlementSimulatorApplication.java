package com.example.payments.settlement;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(SimulationProperties.class)
public class SettlementSimulatorApplication {

    public static final String RESULT_TOPIC = "settlement.result.v1";

    public static void main(String[] args) {
        SpringApplication.run(SettlementSimulatorApplication.class, args);
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    NewTopic settlementResultTopic() {
        return TopicBuilder.name(RESULT_TOPIC).partitions(3).replicas(1).build();
    }
}
