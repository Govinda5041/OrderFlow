package dev.orderflow.domain;

import java.util.Map;
import java.util.UUID;

/** Public message contract. The buyer's identity stays in the API database. */
public record OrderEvent(UUID id, Map<String, Integer> items, int total, boolean simulateDecline, Stage stage) {
    public OrderEvent {
        items = Map.copyOf(items);
    }

    public static OrderEvent submit(Map<String, Integer> items, boolean simulateDecline) {
        return new OrderEvent(UUID.randomUUID(), items, Catalogue.total(items), simulateDecline, Stage.SUBMITTED);
    }

    public OrderEvent advance(Stage next) {
        if (!stage.allows(next)) {
            throw new IllegalStateException("Invalid transition from " + stage + " to " + next);
        }
        return new OrderEvent(id, items, total, simulateDecline, next);
    }
}
