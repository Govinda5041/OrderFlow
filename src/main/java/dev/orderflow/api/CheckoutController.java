package dev.orderflow.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import dev.orderflow.domain.Catalogue;
import dev.orderflow.domain.OrderEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Profile("api")
@RestController
@RequestMapping("/api")
class CheckoutController {
    record Session(String buyer, String csrf, List<Catalogue.Product> products) {}
    record Basket(Map<String, Integer> items, boolean simulateDecline) {}

    private final OrderStore orders;

    CheckoutController(OrderStore orders) {
        this.orders = orders;
    }

    @GetMapping("/session")
    Session session(Principal principal, CsrfToken csrf) {
        return new Session(principal.getName(), csrf.getToken(), Catalogue.PRODUCTS);
    }

    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.ACCEPTED)
    OrderStore.Summary submit(Principal principal, @RequestHeader("Idempotency-Key") UUID key,
                              @RequestBody Basket basket) throws JsonProcessingException {
        OrderEvent order;
        try {
            order = OrderEvent.submit(basket.items(), basket.simulateDecline());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
        return orders.submit(principal.getName(), key, order);
    }

    @GetMapping("/orders")
    ResponseEntity<List<OrderStore.Summary>> history(Principal principal,
                                                      @RequestParam(defaultValue = "0") int page) {
        if (page < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must be non-negative");
        }
        var history = orders.recent(principal.getName(), page);
        return ResponseEntity.ok()
                .header("X-Has-More", Boolean.toString(history.hasMore()))
                .body(history.orders());
    }

    @GetMapping("/orders/{id}")
    OrderStore.Receipt receipt(Principal principal, @PathVariable UUID id) {
        return orders.receipt(principal.getName(), id);
    }
}
