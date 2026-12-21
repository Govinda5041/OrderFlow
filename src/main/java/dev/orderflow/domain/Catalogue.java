package dev.orderflow.domain;

import java.util.List;
import java.util.Map;

/** The demo catalogue uses whole rupees. Prices never come from the browser. */
public final class Catalogue {
    public record Product(String sku, String name, int price, int initialStock) {}

    public static final List<Product> PRODUCTS = List.of(
            new Product("NOTE", "Grid notebook", 240, 24),
            new Product("PEN", "Ink pen", 120, 48),
            new Product("BAG", "Canvas tote", 680, 8)
    );

    private Catalogue() {}

    public static int total(Map<String, Integer> items) {
        if (items == null || items.isEmpty() || items.size() > PRODUCTS.size()) {
            throw new IllegalArgumentException("Choose at least one product from the catalogue");
        }
        int total = 0;
        for (var entry : items.entrySet()) {
            var product = PRODUCTS.stream().filter(p -> p.sku().equals(entry.getKey()))
                    .findFirst().orElseThrow(() -> new IllegalArgumentException("Unknown product"));
            Integer quantity = entry.getValue();
            if (quantity == null || quantity < 1 || quantity > 20) {
                throw new IllegalArgumentException("Quantity must be between 1 and 20 per item");
            }
            total += product.price() * quantity;
        }
        return total;
    }
}
