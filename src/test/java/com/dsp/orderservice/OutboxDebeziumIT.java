package com.dsp.orderservice;

import static org.assertj.core.api.Assertions.assertThat;

import com.dsp.orderservice.order.application.CreateOrderCommand;
import com.dsp.orderservice.order.application.OrderService;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.kafka.KafkaContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Runs the real connector configuration from debezium/. */
@SpringBootTest
class OutboxDebeziumIT extends PostgresIntegrationTest {

    private static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.4.0")
            .withNetwork(NETWORK)
            .withListener("kafka:19092");

    private static final GenericContainer<?> CONNECT = new GenericContainer<>("quay.io/debezium/connect:3.8.0.Final")
            .withNetwork(NETWORK)
            .withExposedPorts(8083)
            .withEnv(Map.of(
                    "BOOTSTRAP_SERVERS", "kafka:19092",
                    "GROUP_ID", "it-connect",
                    "CONFIG_STORAGE_TOPIC", "connect-configs",
                    "OFFSET_STORAGE_TOPIC", "connect-offsets",
                    "STATUS_STORAGE_TOPIC", "connect-status",
                    "CONNECT_CONFIG_STORAGE_REPLICATION_FACTOR", "1",
                    "CONNECT_OFFSET_STORAGE_REPLICATION_FACTOR", "1",
                    "CONNECT_STATUS_STORAGE_REPLICATION_FACTOR", "1"))
            .waitingFor(Wait.forHttp("/connectors").forPort(8083).withStartupTimeout(Duration.ofMinutes(3)));

    private final HttpClient http = HttpClient.newHttpClient();

    @Autowired
    private OrderService orderService;

    @BeforeAll
    static void startInfrastructure() {
        KAFKA.start();
        CONNECT.start();
    }

    @AfterAll
    static void stopInfrastructure() {
        CONNECT.stop();
        KAFKA.stop();
    }

    @Test
    void publishesReserveStockAndRecoversAfterAnInterruption() throws Exception {
        String config = Files.readString(Path.of("debezium/order-outbox-connector.json"))
                .replace("__DB_CDC_PASSWORD__", CDC_PASSWORD);
        rest("PUT", "/connectors/order-outbox-connector/config", config);
        await(this::isRunning);

        try (var consumer = consumer()) {
            consumer.subscribe(List.of("inventory.commands"));
            UUID first = createOrder("first");
            assertReserveStock(poll(consumer), first);

            rest("PUT", "/connectors/order-outbox-connector/stop", "");
            await(() -> status().contains("\"STOPPED\""));
            UUID duringOutage = createOrder("second");
            rest("PUT", "/connectors/order-outbox-connector/resume", "");

            assertReserveStock(poll(consumer), duringOutage);
        }
    }

    private UUID createOrder(String key) {
        return orderService.create(new CreateOrderCommand(key, UUID.randomUUID(), UUID.randomUUID(), "EUR",
                List.of(new CreateOrderCommand.Line(UUID.randomUUID(), 2, BigDecimal.ONE)))).id();
    }

    private static void assertReserveStock(ConsumerRecord<String, String> record, UUID orderId) {
        JsonNode message = JsonMapper.shared().readTree(record.value());
        assertThat(record.key()).isEqualTo(orderId.toString());
        assertThat(message.has("causationId")).isTrue();
        assertThat(message.get("causationId").isNull()).isTrue();
        assertThat(message.get("messageType").asString()).isEqualTo("ReserveStock");
        assertThat(message.get("schemaVersion").asInt()).isEqualTo(1);
        assertThat(message.get("payload").get("orderId").asString()).isEqualTo(orderId.toString());
        assertThat(message.get("payload").get("items").get(0).get("quantity").asInt()).isEqualTo(2);
        assertThat(new String(record.headers().lastHeader("id").value(), StandardCharsets.UTF_8))
                .isEqualTo(message.get("messageId").asString());
    }

    private static KafkaConsumer<String, String> consumer() {
        return new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "it-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.METADATA_MAX_AGE_CONFIG, "1000"),
                new StringDeserializer(), new StringDeserializer());
    }

    private static ConsumerRecord<String, String> poll(KafkaConsumer<String, String> consumer) {
        long deadline = System.nanoTime() + Duration.ofSeconds(90).toNanos();
        while (System.nanoTime() < deadline) {
            var records = consumer.poll(Duration.ofSeconds(1));
            if (!records.isEmpty()) {
                return records.iterator().next();
            }
        }
        throw new AssertionError("No message received");
    }

    private boolean isRunning() {
        String status = status();
        return status.contains("\"tasks\":[{") && !status.contains("FAILED")
                && status.split("RUNNING", -1).length > 2;
    }

    private String status() {
        try {
            return rest("GET", "/connectors/order-outbox-connector/status", "");
        } catch (Exception | AssertionError e) {
            return "";
        }
    }

    private String rest(String method, String path, String body) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(
                        URI.create("http://" + CONNECT.getHost() + ":" + CONNECT.getMappedPort(8083) + path))
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(response.body()).isLessThan(300);
        return response.body();
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(90).toNanos();
        while (!condition.getAsBoolean()) {
            assertThat(System.nanoTime()).as("timed out").isLessThan(deadline);
            Thread.sleep(500);
        }
    }
}
