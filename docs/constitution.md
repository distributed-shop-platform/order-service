# Constitución del proyecto

1. **Spec antes que código.** Ningún cambio de comportamiento se implementa sin una especificación previa.
2. **Los tests verifican la spec.** Cada requisito de la spec debe tener un test que lo compruebe.
3. **Contratos de eventos Kafka versionados.** Los eventos publicados tienen esquema y versión explícitos; los cambios incompatibles requieren nueva versión.
4. **Cada servicio es dueño de su base de datos.** Ningún otro servicio accede directamente a ella.
5. **Configuración por variables de entorno.** Los valores dependientes del entorno se leen de variables de entorno con valores por defecto razonables.
6. **Sin secretos en el repositorio.** Credenciales y claves se gestionan fuera del código.
7. **Entrega at-least-once.** Nunca se asume exactamente-una-vez; todo consumidor es idempotente.

## Criterios de codificación

### Idioma y estilo
- Código e identificadores en inglés; documentación en español.
- DTOs, comandos y eventos como `record`. Inyección por constructor. Sin Lombok.
- Sin abstracciones, patrones ni dependencias sin una necesidad concreta.

### Arquitectura
- El dominio no depende de Spring, JPA, Kafka ni Jackson; las entidades JPA son clases aparte.
- Las transacciones se abren en la capa `application`; los controllers no tienen lógica de negocio.
- La entrada se valida en el borde y las invariantes se protegen en el dominio.
- Nunca publicar a Kafka desde un caso de uso: se escribe en el outbox.

### Datos
- Esquema gestionado solo con migraciones Flyway, inmutables una vez compartidas.
- `open-in-view` desactivado; Hibernate solo valida el esquema.
- Dinero con `BigDecimal`, fechas con `Instant` (UTC), identificadores `UUID`.

### Errores y logs
- Errores de negocio y técnicos con tipos distintos; ningún mensaje se descarta en silencio.
- Logs con `orderId`/`correlationId`, sin datos sensibles.

### Pruebas
- Unitarias en `*Test`, integración (Testcontainers) en `*IT`.
- Hecho significa: tests en verde y criterios de la spec cubiertos; no basta con que compile.
