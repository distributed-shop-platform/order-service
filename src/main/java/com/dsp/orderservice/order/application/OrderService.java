package com.dsp.orderservice.order.application;

import com.dsp.orderservice.messaging.command.CommandEnvelope;
import com.dsp.orderservice.messaging.command.CommandOutbox;
import com.dsp.orderservice.messaging.command.ReserveStock;
import com.dsp.orderservice.order.domain.Order;
import com.dsp.orderservice.order.domain.OrderItem;
import com.dsp.orderservice.saga.application.SagaRepository;
import com.dsp.orderservice.saga.domain.OrderSaga;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Caso de uso "crear pedido". Crea el pedido, su Saga y el comando {@code ReserveStock} en una sola transacción.
 * <p>
 * El comando no se envía a Kafka aquí: se guarda en la tabla outbox y Debezium lo publica después.
 */
@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orders;
    private final SagaRepository sagas;
    private final CommandOutbox outbox;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public OrderService(OrderRepository orders, SagaRepository sagas, CommandOutbox outbox,
                        Clock clock, PlatformTransactionManager transactionManager) {
        this.orders = orders;
        this.sagas = sagas;
        this.outbox = outbox;
        this.clock = clock;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /**
     * Crea un pedido de forma idempotente según la {@code Idempotency-Key}.
     * <p>
     * Flujo:
     * <ol>
     *   <li>Construye el pedido y calcula su hash (cliente, moneda, ítems y precios).</li>
     *   <li>Si la clave ya existe con el mismo hash, devuelve el pedido anterior sin crear nada nuevo.
     *       Si la clave existe con otro hash, lanza {@link IdempotencyKeyReusedException}.</li>
     *   <li>Si no existe, persiste pedido, Saga y outbox en una transacción.</li>
     *   <li>Si dos peticiones con la misma clave llegan a la vez, la restricción única de la base
     *       hace perder a una: en ese caso se devuelve el pedido que ganó.</li>
     * </ol>
     *
     * @param command datos del pedido y clave de idempotencia
     * @return el pedido creado o el ya existente para esa clave
     */
    public Order create(CreateOrderCommand command) {
        // Se trunca a microsegundos, la precisión que guarda Postgres, para que el pedido en memoria coincida con el guardado.
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        Order order = Order.create(UUID.randomUUID(), command.customerId(), command.sellerId(), command.currency(),
                command.items() == null ? null : command.items().stream()
                        .map(line -> new OrderItem(line.productId(), line.quantity(), line.unitPrice()))
                        .toList(),
                now);
        String hash = hash(order);

        Optional<Order> existing = findPrevious(command.idempotencyKey(), hash);
        if (existing.isPresent()) {
            return existing.get();
        }
        try {
            transaction.executeWithoutResult(tx -> persist(order, command.idempotencyKey(), hash, now));
        } catch (DataIntegrityViolationException e) {
            // Una petición concurrente con la misma clave ganó la restricción única: se devuelve el pedido de esa.
            return findPrevious(command.idempotencyKey(), hash).orElseThrow(() -> e);
        }
        log.info("Order created orderId={}", order.id());
        return order;
    }

    /**
     * Devuelve un pedido por id.
     *
     * @param id identificador del pedido
     * @return el pedido encontrado
     * @throws OrderNotFoundException si no existe
     */
    public Order get(UUID id) {
        return transaction.execute(tx -> orders.findById(id).orElseThrow(() -> new OrderNotFoundException(id)));
    }

    /**
     * Busca el pedido asociado a una clave de idempotencia ya usada.
     *
     * @param key  clave de idempotencia enviada por el cliente
     * @param hash hash del pedido actual, para comparar con el guardado
     * @return el pedido previo, o vacío si la clave no se usó antes
     * @throws IdempotencyKeyReusedException si la clave existe pero el contenido cambió
     */
    private Optional<Order> findPrevious(String key, String hash) {
        return transaction.execute(tx -> orders.findByIdempotencyKey(key).map(previous -> {
            if (!previous.requestHash().equals(hash)) {
                throw new IdempotencyKeyReusedException();
            }
            return orders.findById(previous.orderId())
                    .orElseThrow(() -> new OrderNotFoundException(previous.orderId()));
        }));
    }

    /**
     * Guarda en una sola transacción el pedido, su Saga y el comando {@code ReserveStock} en el outbox.
     * Si algo falla, no queda ni el pedido, ni la Saga, ni el comando.
     *
     * @param order pedido nuevo
     * @param key   clave de idempotencia
     * @param hash  hash del contenido
     * @param now   instante de creación, usado también en la cabecera del comando
     */
    private void persist(Order order, String key, String hash, Instant now) {
        OrderSaga saga = OrderSaga.start(UUID.randomUUID(), order.id());
        order.startProcessing();
        orders.add(order, key, hash);
        sagas.add(saga);

        // El id de la Saga viaja como correlationId: la respuesta de Inventory volverá con ese mismo id.
        var payload = new ReserveStock(order.id(), order.items().stream()
                .map(item -> new ReserveStock.Item(item.productId(), item.quantity()))
                .toList());
        outbox.append(ReserveStock.TOPIC, "Order", order.id().toString(), new CommandEnvelope<>(
                UUID.randomUUID(), ReserveStock.TYPE, ReserveStock.VERSION, saga.id(), null, now, payload));
    }

    /**
     * Calcula un SHA-256 del contenido del pedido para detectar una clave reutilizada con datos distintos.
     *
     * @param order pedido a resumir
     * @return hash en hexadecimal
     */
    private static String hash(Order order) {
        StringBuilder canonical = new StringBuilder()
                .append(order.customerId()).append('|').append(order.sellerId()).append('|').append(order.currency());
        order.items().forEach(item -> canonical.append('|').append(item.productId())
                .append(':').append(item.quantity()).append(':').append(item.unitPrice().toPlainString()));
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
