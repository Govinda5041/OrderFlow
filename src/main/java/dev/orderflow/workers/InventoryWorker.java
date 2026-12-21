package dev.orderflow.workers;

import dev.orderflow.domain.Catalogue;
import dev.orderflow.domain.Stage;
import dev.orderflow.messaging.OrderStream;
import jakarta.annotation.PostConstruct;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.ArrayList;

@Profile("inventory")
@Component
class InventoryWorker {
    private static final RedisScript<String> STOCK =
            RedisScript.of(new ClassPathResource("redis/stock.lua"), String.class);

    private final OrderStream stream;
    private final StringRedisTemplate redis;

    InventoryWorker(OrderStream stream, StringRedisTemplate redis) {
        this.stream = stream;
        this.redis = redis;
    }

    @PostConstruct
    void seedMissingProducts() {
        for (var product : Catalogue.PRODUCTS) {
            redis.opsForValue().setIfAbsent("units:" + product.sku(), Integer.toString(product.initialStock()));
        }
    }

    @KafkaListener(topics = OrderStream.TOPIC, groupId = "inventory")
    public void reserveOrRelease(String payload) throws Exception {
        var event = stream.decode(payload);
        if (event.stage() != Stage.SUBMITTED && event.stage() != Stage.DECLINED) {
            return;
        }
        var keys = new ArrayList<String>();
        var args = new ArrayList<String>();
        keys.add("decision:" + event.id());
        args.add(event.stage().name());
        event.items().forEach((sku, quantity) -> {
            keys.add("units:" + sku);
            args.add(quantity.toString());
        });
        String decision = redis.execute(STOCK, keys, args.toArray());
        if (!"SKIP".equals(decision)) {
            stream.send(event.advance(Stage.valueOf(decision)));
        }
    }
}
