package dev.orderflow.workers;

import dev.orderflow.messaging.OrderStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Profile("notification")
@Component
class NotificationWorker {
    private static final Logger log = LoggerFactory.getLogger(NotificationWorker.class);
    private final OrderStream stream;

    NotificationWorker(OrderStream stream) {
        this.stream = stream;
    }

    @KafkaListener(topics = OrderStream.TOPIC, groupId = "notification")
    public void report(String payload) throws Exception {
        var event = stream.decode(payload);
        if (event.stage().terminal()) {
            log.info("Order {} finished with status {}", event.id(), event.stage());
        }
    }
}
