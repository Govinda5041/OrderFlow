package dev.orderflow;

import dev.orderflow.domain.Catalogue;
import dev.orderflow.domain.OrderEvent;
import dev.orderflow.domain.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CheckoutTest {
    @Test
    void pricesBasketInRupeesAndKeepsOneIdThroughPayment() {
        var order = OrderEvent.submit(Map.of("NOTE", 2, "PEN", 1), false);
        assertEquals(600, order.total());
        var paid = order.advance(Stage.RESERVED).advance(Stage.PAID);
        assertEquals(order.id(), paid.id());
        assertTrue(paid.stage().terminal());
        assertThrows(IllegalStateException.class, () -> paid.advance(Stage.DECLINED));
    }

    @Test
    void declineIsPendingUntilInventoryHasBeenReleased() {
        var order = OrderEvent.submit(Map.of("BAG", 1), true);
        assertThrows(IllegalStateException.class, () -> order.advance(Stage.PAID));
        var declined = order.advance(Stage.RESERVED).advance(Stage.DECLINED);
        assertFalse(declined.stage().terminal());
        assertTrue(declined.advance(Stage.CANCELLED).stage().terminal());
        assertTrue(order.advance(Stage.SOLD_OUT).stage().terminal());
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 21, Integer.MAX_VALUE})
    void rejectsInvalidQuantities(int count) {
        assertThrows(IllegalArgumentException.class, () -> Catalogue.total(Map.of("PEN", count)));
    }

    @Test
    void rejectsUnknownItemsAndEmptyBaskets() {
        assertThrows(IllegalArgumentException.class, () -> Catalogue.total(Map.of("FAKE", 1)));
        assertThrows(IllegalArgumentException.class, () -> Catalogue.total(Map.of()));
        assertThrows(IllegalArgumentException.class, () -> Catalogue.total(Collections.singletonMap("PEN", null)));
    }
}
