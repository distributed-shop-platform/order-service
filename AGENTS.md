# AGENTS.md

Guía para agentes de IA que trabajan en este repositorio.

## Antes de cambiar nada
1. Leer [docs/constitution.md](docs/constitution.md) (principios y criterios de código).
2. Leer la spec y el plan de la funcionalidad en curso en [specs/](specs/). Cada carpeta `specs/NNN-<funcionalidad>/` es una funcionalidad incremental. Este AGENTS.md es la fuente de verdad del servicio.

## Stack
- Java 25, Spring Boot 4.2.1, Maven Wrapper
- Spring Web MVC, Data JPA, Validation, Actuator, Spring Kafka (versiones gestionadas por Boot)
- PostgreSQL + Flyway; Debezium (Outbox Event Router) en Kafka Connect
- Kafka y Kafka Connect viven en el repo hermano `platform-infrastructure`

## Comandos
- Compilar y testear: `.\mvnw.cmd -B verify` (requiere JDK 25 en `JAVA_HOME` y Docker en marcha)
- Solo tests unitarios: `.\mvnw.cmd -B test`
- Infraestructura local y arranque: ver [README.md](README.md)

## Estructura (`com.dsp.orderservice`)
- `order.{api,application,domain,infrastructure.persistence}`
- `saga.{application,domain,infrastructure}`
- `messaging.{command,event,infrastructure}`
- `src/main/resources/db/migration/`: migraciones Flyway
- `debezium/`: configuración del conector

## Alcance actual
Funcionalidad en curso: [001-reserve-stock](specs/001-reserve-stock/spec.md). Crear y consultar pedidos, publicar `ReserveStock` vía outbox y consumir la respuesta de Inventory. Sin Payment, Shipping ni compensaciones completas.
