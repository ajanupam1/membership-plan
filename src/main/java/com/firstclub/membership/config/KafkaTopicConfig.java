package com.firstclub.membership.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Declares the orders topic with multiple partitions so partition-by-userId keying is
 * meaningful (one partition would serialize everything regardless of key).
 *
 * <p>Active only under the {@code kafka} profile. In the default (no-Docker) run there is no
 * broker, so no topic is declared and Spring's admin makes no connection attempt.
 */
@Configuration
@Profile("kafka")
public class KafkaTopicConfig {

    @Bean
    public NewTopic ordersTopic(@Value("${app.kafka.orders-topic}") String topic,
                                @Value("${app.kafka.orders-partitions}") int partitions) {
        return TopicBuilder.name(topic).partitions(partitions).replicas(1).build();
    }
}
