# Plan 001: Reservar stock

Implementa [spec.md](spec.md): creación de pedidos, `ReserveStock` vía Outbox y consumo de `inventory.events` con Inbox.

## Decisiones
| Tema | Decisión |
|---|---|
| Routing Outbox | Columna `destination` (topic) y `route.by.field=destination`. `aggregatetype` es el tipo de agregado. |
| Formato | La columna `payload` (jsonb) guarda el sobre completo. `table.expand.json.payload=true`, valor JSON sin schema, key String = `orderId`. |
| Saga | `correlationId` = id de la Saga. `causationId` = null en `ReserveStock`. |
| Inventory | Contrato provisional simulado en pruebas. Topic `inventory.events`. |
| Idempotencia | Hash del cuerpo normalizado: `OrderItem` fija el precio a escala 2, así `10` y `10.00` producen el mismo hash. |
| Errores de consumo | Técnicos: reintentos con backoff (1 s, x2, 3 reintentos) y luego DLT. Negocio o inválidos: DLT directo. |

## Diseño técnico
- **Dominio:** `Order` (PENDING → PROCESSING → CONFIRMED/CANCELLED) y `OrderSaga` con transiciones explícitas que validan el paso actual. `order.domain` no depende de Spring, JPA ni Kafka.
- **Persistencia (Flyway, `ddl-auto=validate`):** `orders` (clave de idempotencia única y hash), `order_items`, `order_saga`, `outbox_message`, y `inbox_message(message_id uuid PK, processed_at)`.
- **Consumidor:** `InventoryEventsListener` sobre `inventory.events` con `DefaultErrorHandler` (backoff) y `DeadLetterPublishingRecoverer` al `.dlt`. `InventoryResultHandler` es transaccional: inserta en Inbox (`ON CONFLICT DO NOTHING` para duplicados) y actualiza pedido y Saga. Si falla, la transacción revierte la marca de Inbox.
- **Búsqueda de Saga:** por `correlationId`, que es su clave primaria. No hace falta índice extra.

## Infraestructura
- **order-service:** `compose.yaml` con PostgreSQL (`wal_level=logical`), usuario de replicación para Debezium y conector en `debezium/`. Ya existe.
- **platform-infrastructure:** Kafka Connect con Debezium y creación de topics, incluidos `inventory.events` e `inventory.events.dlt`.

## Pruebas
Las del spec, sección 8. Pocas y con foco en el comportamiento:
- Unitarias: `InventoryResultHandler` (duplicado ignorado, Saga que no espera inventario) y transiciones de la Saga y del pedido.
- Integración (Testcontainers): StockReserved avanza la Saga, StockRejected cancela el pedido, mensaje inválido a DLT, y Outbox → Debezium → `inventory.commands`.

## Modelos
`claude-haiku-5.5` para implementar y revisar. Nada de Opus.
