package dev.orderflow.api;

import dev.orderflow.domain.Stage;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HistoryPageTest {
    @ParameterizedTest
    @CsvSource({"0,0,false", "19,19,false", "20,20,false", "21,20,true"})
    void exposesNextPageOnlyWhenAnExtraOrderExists(int count, int shown, boolean hasMore) {
        var rows = IntStream.range(0, count)
                .mapToObj(i -> new OrderStore.Summary(new UUID(0, i), Instant.EPOCH.minusSeconds(i),
                        Map.of("NOTE", 1), 240, false, Stage.PAID))
                .toList();

        var page = OrderStore.HistoryPage.fromRows(rows);

        assertEquals(hasMore, page.hasMore());
        assertEquals(rows.subList(0, shown), page.orders());
    }
}
