# order-service

Servicio de pedidos: crea y consulta pedidos y publica `ReserveStock` en `inventory.commands` mediante Transactional Outbox y Debezium. Ver [spec](specs/001-reserve-stock/spec.md) y [plan](specs/001-reserve-stock/plan.md).

## Requisitos
- JDK 25 (`JAVA_HOME` debe apuntar a él; el `java` del PATH en esta máquina es 8).
- Docker Desktop (infraestructura local y tests de integración).
- El repositorio hermano `platform-infrastructure` (Kafka y Kafka Connect).

## Levantar en local

```powershell
# 1. Kafka, topics y Kafka Connect
docker compose -f ..\platform-infrastructure\compose.yaml up -d

# 2. PostgreSQL (la primera vez, crear .env a partir de .env.example y rellenar las contraseñas)
docker compose up -d order-postgres

# 3. La aplicación (o desde el IDE, con el directorio de trabajo en la raíz del repo)
$env:JAVA_HOME = "$env:USERPROFILE\.jdks\openjdk-25.0.1"
.\mvnw.cmd spring-boot:run

# 4. Una vez, con la app ya arrancada (las migraciones crean la publicación)
docker compose run --rm register-connector
```

Si cambias las contraseñas de `.env` después del primer arranque, hay que borrar el volumen (`docker compose down -v`, **borra los datos**).

## Probar

```powershell
$body = '{"customerId":"11111111-1111-1111-1111-111111111111","sellerId":"33333333-3333-3333-3333-333333333333","currency":"EUR","items":[{"productId":"22222222-2222-2222-2222-222222222222","quantity":2,"unitPrice":10.50}]}'
Invoke-RestMethod http://localhost:8080/api/orders -Method Post -ContentType application/json -Headers @{ "Idempotency-Key" = [guid]::NewGuid().ToString() } -Body $body
```

El comando aparece en el topic `inventory.commands`. Estado del conector: `http://localhost:8083/connectors/order-outbox-connector/status`.

## Cómo se procesa la respuesta de Inventory

1. Inventory publica `StockReserved` o `StockRejected` en `inventory.events`. Spring Kafka llama al [listener](src/main/java/com/dsp/orderservice/messaging/infrastructure/InventoryEventsListener.java), que lee el JSON.
2. El [handler](src/main/java/com/dsp/orderservice/saga/application/InventoryResultHandler.java) registra el `messageId` en el inbox y busca la Saga por `correlationId`. Si el mensaje ya se procesó, no vuelve a aplicarlo.
3. Si la Saga espera a Inventory, `StockReserved` la avanza a PAYMENT y el pedido sigue en PROCESSING; `StockRejected` cancela el pedido y falla la Saga. El registro del inbox y los cambios se confirman juntos en una transacción.
4. La [configuración de errores](src/main/java/com/dsp/orderservice/messaging/infrastructure/InventoryEventsErrorHandlingConfig.java) envía los mensajes rechazados por la validación o inesperados a `inventory.events.dlt`. Ante errores técnicos, reintenta tres veces (1, 2 y 4 segundos) antes de enviarlos allí.

El listener, el handler y el repositorio del inbox separan la recepción por Kafka, las reglas de la Saga y la persistencia. El contrato de Inventory es provisional: ver [spec](specs/001-reserve-stock/spec.md).

## Tests

```powershell
.\mvnw.cmd -B test      # unitarios
.\mvnw.cmd -B verify    # incluye integración (necesita Docker)
```

## Configuración
Variables de entorno (el fichero `.env` también se lee al arrancar): `SERVER_PORT` (8080), `KAFKA_BOOTSTRAP_SERVERS` (localhost:9092), `DB_URL` (`jdbc:postgresql://localhost:5433/orderdb`), `DB_USERNAME` (order_app), `DB_PASSWORD`, `DB_CDC_USER` (order_cdc).

Health check: `http://localhost:8080/actuator/health`.

Limitaciones conocidas: la validación de eventos no comprueba todos los campos obligatorios del esquema provisional (por ejemplo, `causationId`, `occurredAt` y `reason` en un rechazo); el outbox no se purga; si el conector está parado mucho tiempo y se supera `max_slot_wal_keep_size` (1 GB), el slot se invalida.

Principios del proyecto: [docs/constitution.md](docs/constitution.md).
