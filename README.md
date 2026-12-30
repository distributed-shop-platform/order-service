# order-service

Servicio de pedidos de la plataforma distribuida (Spring Boot 4.2.1, Spring Kafka).

## Requisitos
- JDK 25 (`JAVA_HOME` debe apuntar a un JDK 25; el `java` del PATH en esta máquina es 8).
- Maven no hace falta: se usa el Maven Wrapper incluido.
- Broker Kafka: todavía no se proporciona. La app arranca sin él, pero la conexión fallará al usarlo. Por defecto usa `localhost:9092`.

## Ejecutar

```powershell
$env:JAVA_HOME = "$env:USERPROFILE\.jdks\openjdk-25.0.1"
.\mvnw.cmd -B -q verify          # compilar y testear
.\mvnw.cmd spring-boot:run       # arrancar en http://localhost:8080
```

Variables de entorno opcionales:
- `SERVER_PORT` (por defecto `8080`)
- `KAFKA_BOOTSTRAP_SERVERS` (por defecto `localhost:9092`)

Health check: `http://localhost:8080/actuator/health`.

Principios del proyecto: [docs/constitution.md](docs/constitution.md).
