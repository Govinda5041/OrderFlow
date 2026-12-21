package dev.orderflow.api;

import dev.orderflow.domain.Stage;
import dev.orderflow.messaging.OrderStream;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Profile("api")
@Component
@EnableScheduling
public class OrderRelay {
    private final JdbcTemplate db;
    private final OrderStream stream;
    private final OrderStore store;

    OrderRelay(JdbcTemplate db, OrderStream stream, OrderStore store) {
        this.db = db;
        this.stream = stream;
        this.store = store;
    }

    @Scheduled(fixedDelay = 150)
    @Transactional(rollbackFor = Exception.class)
    public void dispatch() throws Exception {
        record Pending(UUID id, String payload) {}
        var pending = db.query("""
                SELECT id, payload FROM orders
                WHERE published_at IS NULL ORDER BY created_at
                LIMIT 1 FOR UPDATE SKIP LOCKED
                """, (rs, i) -> new Pending(rs.getObject(1, UUID.class), rs.getString(2)));
        if (pending.isEmpty()) {
            return;
        }
        var entry = pending.getFirst();
        stream.publish(entry.id(), entry.payload());
        db.update("UPDATE orders SET published_at = now() WHERE id = ?", entry.id());
    }

    @KafkaListener(topics = OrderStream.TOPIC, groupId = "checkout-history")
    public void update(String payload) throws Exception {
        var event = stream.decode(payload);
        if (event.stage() != Stage.SUBMITTED) {
            store.apply(event);
        }
    }
}
