package dev.orderflow.workers;

import dev.orderflow.domain.Stage;
import dev.orderflow.messaging.OrderStream;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Profile("payment")
@Component
class PaymentWorker {
    private final OrderStream stream;

    PaymentWorker(OrderStream stream) {
        this.stream = stream;
    }

    @KafkaListener(topics = OrderStream.TOPIC, groupId = "payment")
    public void authorize(String payload) throws Exception {
        var event = stream.decode(payload);
        if (event.stage() == Stage.RESERVED) {
            // A deterministic simulator: replay never changes the decision or charges a card.
            stream.send(event.advance(event.simulateDecline() ? Stage.DECLINED : Stage.PAID));
        }
    }
}
