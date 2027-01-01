package com.dsp.orderservice.order.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dsp.orderservice.PostgresIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
class OrderApiIT extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void clean() {
        jdbc.execute("TRUNCATE orders, order_items, order_saga, outbox_message");
    }

    private static String body(int quantity) {
        return """
                {"customerId":"%s","sellerId":"%s","currency":"EUR",
                 "items":[{"productId":"%s","quantity":%d,"unitPrice":10.50}]}
                """.formatted(UUID.nameUUIDFromBytes("c".getBytes()), UUID.nameUUIDFromBytes("s".getBytes()),
                UUID.nameUUIDFromBytes("p".getBytes()), quantity);
    }

    private ResultActions create(String key, String body) throws Exception {
        var request = post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(body);
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        return mvc.perform(request);
    }

    private static String orderId(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.orderId");
    }

    private long count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class);
    }

    @Test
    void createsAPendingOrderWithSagaAndOutboxMessageAndReadsItBack() throws Exception {
        String id = orderId(create("k1", body(2))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PROCESSING")));

        mvc.perform(get("/api/orders/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROCESSING"))
                .andExpect(jsonPath("$.sellerId").value(UUID.nameUUIDFromBytes("s".getBytes()).toString()))
                .andExpect(jsonPath("$.total").value(21.0));
        var row = jdbc.queryForMap("""
                SELECT aggregateid, destination, type, payload->>'messageType' AS message_type,
                       payload->'payload'->>'orderId' AS order_id,
                       payload->>'correlationId' = (SELECT id::text FROM order_saga) AS correlated
                FROM outbox_message
                """);
        assertThat(row).containsEntry("aggregateid", id)
                .containsEntry("destination", "inventory.commands")
                .containsEntry("type", "ReserveStock")
                .containsEntry("message_type", "ReserveStock")
                .containsEntry("order_id", id)
                .containsEntry("correlated", true);
    }

    @Test
    void repeatedKeyDoesNotDuplicateAndDifferentBodyIsRejected() throws Exception {
        String first = orderId(create("k1", body(2)));

        assertThat(orderId(create("k1", body(2)).andExpect(status().isAccepted()))).isEqualTo(first);
        create("k1", body(3)).andExpect(status().isUnprocessableContent());
        assertThat(count("orders")).isOne();
        assertThat(count("outbox_message")).isOne();
    }

    @Test
    void concurrentRequestsWithTheSameKeyCreateOneOrder() throws Exception {
        try (var executor = Executors.newFixedThreadPool(8)) {
            List<String> ids = executor.invokeAll(IntStream.range(0, 16)
                            .<java.util.concurrent.Callable<String>>mapToObj(
                                    i -> () -> orderId(create("same", body(1)).andExpect(status().isAccepted())))
                            .toList())
                    .stream().map(future -> future.resultNow()).distinct().toList();

            assertThat(ids).hasSize(1);
        }
        assertThat(count("orders")).isOne();
        assertThat(count("outbox_message")).isOne();
    }

    @Test
    void outboxFailureRollsBackTheOrderAndSaga() {
        jdbc.execute("ALTER TABLE outbox_message ADD CONSTRAINT reject_all CHECK (false) NOT VALID");
        try {
            assertThatThrownBy(() -> create("k1", body(1))).hasMessageContaining("reject_all");
        } finally {
            jdbc.execute("ALTER TABLE outbox_message DROP CONSTRAINT reject_all");
        }

        assertThat(count("orders")).isZero();
        assertThat(count("order_saga")).isZero();
    }

    @Test
    void rejectsInvalidRequestsAndUnknownOrders() throws Exception {
        create(null, body(1)).andExpect(status().isBadRequest());
        create("k1", body(0)).andExpect(status().isBadRequest());
        create("k".repeat(101), body(1)).andExpect(status().isBadRequest());
        create("k1", body(1).replace("EUR", "ZZZ")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/orders/{id}", UUID.randomUUID())).andExpect(status().isNotFound());
        assertThat(count("orders")).isZero();
    }
}
