# SPEC 001: Reservar stock

## 1. Objetivo

Un cliente crea un pedido y Order Service solicita la reserva de stock a Inventory. Order Service recibe el resultado de Inventory y avanza la Saga. Si no hay stock, el pedido se cancela.

Esta funcionalidad es la primera de la Saga. Pago, envío y compensaciones completas quedan para funcionalidades posteriores.

El servicio y sus reglas generales están en [AGENTS.md](../../AGENTS.md) y [constitution.md](../../docs/constitution.md).

## 2. Dominio

- `Order`: agregado raíz. `OrderStatus`: PENDING, PROCESSING, CONFIRMED, CANCELLED.
- `OrderItem`: `productId`, `quantity` (> 0), `unitPrice` (>= 0, máximo 2 decimales).
- Pedido: `customerId`, `sellerId`, `currency` (ISO 4217). El servidor calcula el total.
- `unitPrice` lo envía el cliente, **no es confiable** y es provisional hasta que exista un catálogo.
- `OrderSaga`: estado (`RUNNING`, `COMPENSATING`, `COMPLETED`, `FAILED`) y paso (`INVENTORY`, `PAYMENT`, `SHIPPING`, `DONE`). Cada pedido tiene una Saga.
- El estado comercial del pedido está separado del estado interno de la Saga. El cliente no puede establecer estados ni pasos.

## 3. API REST

- `POST /api/orders`: crear pedido. Contrato: [create-order.request.schema.json](contracts/create-order.request.schema.json).
- `GET /api/orders/{id}`: consultar pedido.

La creación:
1. Valida los datos.
2. Persiste el pedido en PENDING y lo pasa a PROCESSING; la Saga en `RUNNING/INVENTORY` y el mensaje `ReserveStock` en el Outbox, en una única transacción PostgreSQL.
3. Responde 202 Accepted con cabecera `Location` y `{orderId, status}`, donde `status` es PROCESSING.

La consulta devuelve pedido, items, total y estado comercial. No devuelve la Saga. Un pedido inexistente responde 404. Los errores usan `ProblemDetail`.

### Idempotencia de la creación

- `Idempotency-Key` (1 a 100 caracteres) es obligatoria. Si falta, 400.
- Misma clave y mismo cuerpo: 202 con el mismo `orderId`, sin crear otro pedido.
- Misma clave y cuerpo distinto: 422.
- "Mismo cuerpo" se compara sobre valores normalizados: `10` y `10.00` son iguales.
- La unicidad la garantiza la base de datos, también ante peticiones concurrentes.

## 4. Mensajería

| Dirección | Topic | Key | Contrato |
|---|---|---|---|
| Salida (Outbox → Debezium) | `inventory.commands` | `orderId` | [reserve-stock.v1](contracts/reserve-stock.v1.schema.json) |
| Entrada | `inventory.events` | `orderId` | [inventory-stock-result.v1](contracts/inventory-stock-result.v1.schema.json) |

Todos los mensajes incluyen `messageId`, `messageType`, `schemaVersion`, `correlationId`, `causationId`, `occurredAt` y `payload`.

- `correlationId` = id de la Saga.
- `ReserveStock`: `causationId` = null.
- Respuesta de Inventory: `causationId` = `messageId` del `ReserveStock` que responde.

**Contratos provisionales.** El contrato de `inventory.events` lo define este servicio como simulación hasta que el equipo de Inventory lo confirme. No cambiar el contrato sin acuerdo con ese equipo. En las pruebas, Inventory se simula publicando en `inventory.events`.

## 5. Consumo de la respuesta de Inventory

Mensajes aceptados:
- `StockReserved`: la Saga pasa de `INVENTORY` a `PAYMENT` y sigue en `RUNNING`. El pedido sigue PROCESSING. Todavía no se envía nada a Payment.
- `StockRejected`: el pedido pasa a CANCELLED, la Saga a `FAILED` (paso `INVENTORY`). No hace falta compensar porque el primer paso no tiene nada que deshacer.

Reglas:
- Buscar la Saga por `correlationId` y comprobar que el `orderId` coincide.
- Validar la transición: solo se aplica si la Saga está en `RUNNING/INVENTORY`. Cualquier otro caso es inesperado.
- **Inbox**: registrar el `messageId` procesado con una restricción de unicidad. El registro Inbox y los cambios de pedido y Saga van en la misma transacción.
- Un mensaje duplicado se ignora sin cambiar estado.
- **Errores técnicos** (base de datos caída, por ejemplo): reintentos con backoff. Tras agotarlos, el mensaje va al Dead Letter Topic `inventory.events.dlt`.
- **Errores de negocio o mensajes inválidos** (esquema incorrecto, tipo desconocido, Saga inexistente o en estado inesperado): van directamente al DLT. No se descartan en silencio ni cambian la Saga.
- Los registros del Outbox se conservan (la purga queda pendiente).

## 6. Fuera de alcance

- Payment y Shipping, y sus comandos.
- Compensaciones de Inventory o Payment.
- Transición del pedido a CONFIRMED (pendiente de Payment y Shipping).
- Historial de estados del pedido (FR-10 de platform-docs): funcionalidad posterior.
- Publicación en `order.events`.
- Dashboard, Kubernetes y observabilidad avanzada.
- Dockerfile de la aplicación.

## 7. Infraestructura

- PostgreSQL propio con `wal_level=logical`.
- Kafka Connect con Debezium (Outbox Event Router) en `platform-infrastructure`.
- Conector con usuario de replicación propio y permisos mínimos.
- Consumidor con su propio consumer group y reintentos configurados.

## 8. Pruebas

Solo lo necesario para cubrir el comportamiento de esta funcionalidad:
- Dominio y transiciones de la Saga (`StockReserved` y `StockRejected`).
- Un `StockReserved` lleva la Saga a PAYMENT y no cambia el pedido.
- Un `StockRejected` cancela el pedido y falla la Saga.
- Un mensaje duplicado no altera el estado.
- Un mensaje inválido o inesperado va al DLT y no cambia la Saga.
- Atomicidad del pedido, la Saga y el Outbox (ya existente).
- Flujo completo: POST → Outbox → Debezium → `inventory.commands`, y respuesta simulada en `inventory.events`.

## 9. Criterios de aceptación

- Un cliente crea y consulta un pedido, y el `ReserveStock` llega a `inventory.commands` con la key `orderId`.
- Con `StockReserved`, la Saga queda en `RUNNING/PAYMENT` y el pedido en PROCESSING.
- Con `StockRejected`, el pedido queda CANCELLED y la Saga en `FAILED`.
- Un mensaje duplicado no cambia el estado.
- Un mensaje inválido termina en el DLT sin alterar la Saga.
- `mvn verify` en verde.
