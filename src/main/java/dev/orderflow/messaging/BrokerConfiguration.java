package dev.orderflow.messaging;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
class BrokerConfiguration {
    @Bean
    NewTopic lifecycleTopic() {
        return TopicBuilder.name(OrderStream.TOPIC).partitions(3).replicas(1).build();
    }

    @Bean
    DefaultErrorHandler retryListener() {
        // Preserve ordering during infrastructure outages. A poison record needs operator action.
        return new DefaultErrorHandler(new FixedBackOff(2000, FixedBackOff.UNLIMITED_ATTEMPTS));
    }
}
