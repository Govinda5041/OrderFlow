package dev.orderflow.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.orderflow.domain.OrderEvent;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
public class OrderStream {
    public static final String TOPIC = "orderflow.lifecycle.v1";

    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;

    public OrderStream(KafkaTemplate<String, String> kafka, ObjectMapper json) {
        this.kafka = kafka;
        this.json = json;
    }

    public OrderEvent decode(String payload) throws JsonProcessingException {
        return json.readValue(payload, OrderEvent.class);
    }

    public void send(OrderEvent event) throws Exception {
        publish(event.id(), json.writeValueAsString(event));
    }

    // A listener may finish only after Kafka has acknowledged the follow-up event.
    public void publish(UUID id, String payload) throws Exception {
        kafka.send(TOPIC, id.toString(), payload).get(20, TimeUnit.SECONDS);
    }
}
