package com.dsp.orderservice.messaging.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.dsp.orderservice.PostgresIntegrationTest;
import com.dsp.orderservice.messaging.event.InventoryStockResult;
import com.dsp.orderservice.order.application.CreateOrderCommand;
import com.dsp.orderservice.order.application.OrderService;
import com.dsp.orderservice.order.domain.OrderStatus;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.kafka.KafkaContainer;

@SpringBootTest
class InventoryEventsIT extends PostgresIntegrationTest {

    private static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.4.0");

    static {
        KAFKA.start();
    }

    @Autowired
    private OrderService orderService;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void kafka(DynamicPropertyRegistry registry) {
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
    }

    @AfterAll
    static void stopKafka() {
        KAFKA.stop();
    }

    @Test
    void stockReservedAdvancesSagaToPayment() throws Exception {
        UUID orderId = createOrder("reserved");

        send(InventoryStockResult.STOCK_RESERVED, orderId, null);

        await(() -> sagaState(orderId).equals("RUNNING/PAYMENT"));
        assertThat(orderService.get(orderId).status()).isEqualTo(OrderStatus.PROCESSING);
    }

    @Test
    void stockRejectedCancelsOrderAndFailsSaga() throws Exception {
        UUID orderId = createOrder("rejected");

        send(InventoryStockResult.STOCK_REJECTED, orderId, "OUT_OF_STOCK");

        await(() -> sagaState(orderId).equals("FAILED/INVENTORY"));
        assertThat(orderService.get(orderId).status()).isEqualTo(OrderStatus.CANCELLED);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"null", "{\"messageType\":\"StockReserved\""})
    void invalidMessageGoesToDeadLetterTopicWithoutChangingSaga(String invalid) throws Exception {
        UUID orderId = createOrder("invalid-" + UUID.randomUUID());

        try (var consumer = consumer()) {
            consumer.subscribe(List.of(InventoryEventsErrorHandlingConfig.DEAD_LETTER_TOPIC));
            kafkaTemplate.send(InventoryStockResult.TOPIC, orderId.toString(), invalid).get();

            ConsumerRecord<String, String> dead = poll(consumer, orderId.toString());
            assertThat(dead.value()).isEqualTo(invalid);
        }
        assertThat(sagaState(orderId)).isEqualTo("RUNNING/INVENTORY");
    }

    private UUID createOrder(String key) {
        return orderService.create(new CreateOrderCommand(key, UUID.randomUUID(), UUID.randomUUID(), "EUR",
                List.of(new CreateOrderCommand.Line(UUID.randomUUID(), 1, BigDecimal.ONE)))).id();
    }

    private void send(String messageType, UUID orderId, String reason) throws Exception {
        String reasonJson = reason == null ? "null" : "\"" + reason + "\"";
        String json = """
                {"messageId":"%s","messageType":"%s","schemaVersion":1,"correlationId":"%s",
                 "causationId":null,"occurredAt":"2026-01-01T00:00:00Z",
                 "payload":{"orderId":"%s","reason":%s}}
                """.formatted(UUID.randomUUID(), messageType, sagaId(orderId), orderId, reasonJson);
        kafkaTemplate.send(InventoryStockResult.TOPIC, orderId.toString(), json).get();
    }

    private String sagaId(UUID orderId) {
        return jdbcTemplate.queryForObject("select id::text from order_saga where order_id = ?", String.class, orderId);
    }

    private String sagaState(UUID orderId) {
        return jdbcTemplate.queryForObject(
                "select status || '/' || step from order_saga where order_id = ?", String.class, orderId);
    }

    private static KafkaConsumer<String, String> consumer() {
        return new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "it-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest"),
                new StringDeserializer(), new StringDeserializer());
    }

    private static ConsumerRecord<String, String> poll(KafkaConsumer<String, String> consumer, String key) {
        long deadline = System.nanoTime() + Duration.ofSeconds(90).toNanos();
        while (System.nanoTime() < deadline) {
            for (var record : consumer.poll(Duration.ofSeconds(1))) {
                if (key.equals(record.key())) {
                    return record;
                }
            }
        }
        throw new AssertionError("No dead letter received");
    }

    private static void await(Supplier<Boolean> condition) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        while (!condition.get()) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("Condition not met in time");
            }
            Thread.sleep(200);
        }
    }
}
