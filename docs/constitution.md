# Constitución del proyecto

1. **Spec antes que código.** Ningún cambio de comportamiento se implementa sin una especificación previa.
2. **Los tests verifican la spec.** Cada requisito de la spec debe tener un test que lo compruebe.
3. **Contratos de eventos Kafka versionados.** Los eventos publicados tienen esquema y versión explícitos; los cambios incompatibles requieren nueva versión.
4. **Cada servicio es dueño de su base de datos.** Ningún otro servicio accede directamente a ella.
5. **Configuración por variables de entorno.** Los valores dependientes del entorno se leen de variables de entorno con valores por defecto razonables.
6. **Sin secretos en el repositorio.** Credenciales y claves se gestionan fuera del código.
