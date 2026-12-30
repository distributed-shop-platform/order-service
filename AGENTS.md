# AGENTS.md

Guía para agentes de IA que trabajan en este repositorio.

## Stack
- Java 25
- Spring Boot 4.2.1 (web MVC, actuator)
- Spring Kafka 4.2.1 (gestionado por Spring Boot; no fijar versión en el pom)
- Maven Wrapper (`mvnw` / `mvnw.cmd`)

## Comandos
- Compilar y testear: `.\mvnw.cmd -B -q verify` (Windows) o `./mvnw -B -q verify`
- Arrancar: `.\mvnw.cmd spring-boot:run`
- Requiere `JAVA_HOME` apuntando a un JDK 25.

## Estructura
- `src/main/java/com/dsp/orderservice/`: código de la aplicación.
- `src/main/resources/application.yaml`: configuración (variables de entorno).
- `src/test/java/`: tests.
- `docs/constitution.md`: principios del proyecto (leer antes de cambiar nada).

## Convenciones
- Especificar el cambio antes de implementarlo; los tests verifican la spec.
- Eventos Kafka con contrato versionado.
- Configuración solo por variables de entorno; sin secretos en el repo.
- Fuera de alcance por ahora: Dockerfile, compose, base de datos, JPA, productores/consumidores.
- Commits y mensajes en español o inglés, sin cambios no relacionados.

Principios completos: [docs/constitution.md](docs/constitution.md).
