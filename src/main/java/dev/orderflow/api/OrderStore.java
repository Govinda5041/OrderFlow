package dev.orderflow.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.orderflow.domain.OrderEvent;
import dev.orderflow.domain.Stage;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Profile("api")
@Repository
public class OrderStore {
    public record Summary(UUID id, Instant createdAt, Map<String, Integer> items, int total,
                          boolean simulateDecline, Stage stage) {}
    public record Step(Stage stage, Instant recordedAt) {}
    public record Receipt(Summary order, List<Step> history) {}
    public record HistoryPage(List<Summary> orders, boolean hasMore) {
        static final int SIZE = 20;

        static HistoryPage fromRows(List<Summary> rows) {
            int count = Math.min(SIZE, rows.size());
            return new HistoryPage(List.copyOf(rows.subList(0, count)), rows.size() > SIZE);
        }
    }

    private final JdbcTemplate db;
    private final ObjectMapper json;

    OrderStore(JdbcTemplate db, ObjectMapper json) {
        this.db = db;
        this.json = json;
    }

    @Transactional
    public Summary submit(String buyer, UUID key, OrderEvent event) throws JsonProcessingException {
        // The payload and pending delivery marker live on the same row.
        int inserted = db.update("""
                INSERT INTO orders (id, buyer, request_key, payload, stage)
                VALUES (?, ?, ?, ?, 'SUBMITTED')
                ON CONFLICT (buyer, request_key) DO NOTHING
                """, event.id(), buyer, key, json.writeValueAsString(event));
        if (inserted == 1) {
            record(event);
        }
        Summary saved = db.queryForObject("SELECT * FROM orders WHERE buyer = ? AND request_key = ?",
                summary(), buyer, key);
        if (!saved.items().equals(event.items()) || saved.simulateDecline() != event.simulateDecline()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Key already used for another basket");
        }
        return saved;
    }

    public HistoryPage recent(String buyer, int page) {
        // Read one extra row to distinguish a full last page from a page with a successor.
        var rows = db.query("""
                SELECT * FROM orders WHERE buyer = ?
                ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?
                """, summary(), buyer, HistoryPage.SIZE + 1, (long) HistoryPage.SIZE * page);
        return HistoryPage.fromRows(rows);
    }

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Receipt receipt(String buyer, UUID id) {
        Summary order = db.query("SELECT * FROM orders WHERE buyer = ? AND id = ?", summary(), buyer, id)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var steps = db.query("""
                SELECT stage, recorded_at FROM order_history WHERE order_id = ? ORDER BY sequence
                """, (rs, i) -> new Step(Stage.valueOf(rs.getString(1)), rs.getTimestamp(2).toInstant()), id);
        return new Receipt(order, steps);
    }

    @Transactional
    public void apply(OrderEvent event) {
        String current = db.queryForObject("SELECT stage FROM orders WHERE id = ? FOR UPDATE",
                String.class, event.id());
        if (Stage.valueOf(current).allows(event.stage())) {
            db.update("UPDATE orders SET stage = ? WHERE id = ?", event.stage().name(), event.id());
            record(event);
        }
    }

    private void record(OrderEvent event) {
        db.update("INSERT INTO order_history(order_id, stage) VALUES (?, ?)", event.id(), event.stage().name());
    }

    private RowMapper<Summary> summary() {
        return (rs, row) -> {
            try {
                var original = json.readValue(rs.getString("payload"), OrderEvent.class);
                return new Summary(original.id(), rs.getTimestamp("created_at").toInstant(), original.items(),
                        original.total(), original.simulateDecline(), Stage.valueOf(rs.getString("stage")));
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("Unreadable order payload", e);
            }
        };
    }
}
