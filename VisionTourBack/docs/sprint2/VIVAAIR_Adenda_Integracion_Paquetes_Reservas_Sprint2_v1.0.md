# VIVAAIR — Adenda técnica de integración Paquetes–Reservas

**Versión:** 1.0 | **Sprint:** 2 | **Destinatarios:** DV1 (Reservas), DV3 (Paquetes).  
**DV2 (Pagos):** informado del orden común de bloqueos; no requiere cambios en sus interfaces ni lógica.  
**Complementa:** Backend Reservas v2.3, Contrato Reservas–Pagos v1.7 y Backend Paquetes v1.0. No sustituye los documentos ya entregados.

## 1. Objetivo y alcance del cambio

Concretar la fuente única de cupos y el acceso concurrente a las salidas, previstos en Reservas v2.3 §§4.1–4.2 y Contrato v1.7 §§4.4–5.1. Paquetes muestra disponibilidad y Reservas realiza la validación definitiva dentro de su transacción. No se modifica ninguna regla de pago, corrección, retención o vencimiento.

| Componente | Cambio |
|---|---|
| DV1 | Extraer/reutilizar la consulta de ocupación en DisponibilidadSalidaService; usarla en creación; incorporar bloqueo del paquete antes de salida en creación. |
| DV3 | Publicar entidades y repositorios de Paquetes/Salidas, consumir disponibilidad y bloquear paquete al desactivar/agregar salida. |
| DV2 | Ninguna modificación funcional ni de firmas; conserva el coordinador y orden de bloqueos existente. |

No añadir tablas ni columnas a Reservas/Pagos, ni cambiar sus diez endpoints, DTOs, interfaces o cinco firmas del coordinador. En caso de discrepancia técnica, esta adenda precisa únicamente disponibilidad, datos de Paquetes y bloqueo concurrente; el contrato v1.7 sigue vigente para todo lo demás.

## 2. Datos compartidos y propietarios

| Dato | Fuente | Propietario |
|---|---|---|
| Identificador de salida | salidas_programadas.id | DV3 |
| Fecha de salida | salidas_programadas.fecha_salida (DATE) | DV3 |
| Capacidad total | salidas_programadas.cupos_totales | DV3 |
| Estado de salida | salidas_programadas.estado | DV3 |
| Paquete de salida | salidas_programadas.paquete_id | DV3 |
| Precio unitario vigente | paquetes.precio (DECIMAL(10,2), PEN) | DV3 |
| Estado comercial | paquetes.estado | DV3 |
| Nombre de paquete | paquetes.nombre | DV3 |
| Personas ocupadas y límites | reservas | DV1 |

DV3 crea `PaqueteTuristico`, `SalidaProgramada`, `EstadoPaquete { BORRADOR, PUBLICADO, INACTIVO }` y `EstadoSalida { DISPONIBLE, CANCELADA }` una sola vez. Adaptar nombres Java al repositorio real. Solo PUBLICADO e INACTIVO se usan en paquetes del Sprint 2; salidas se crean DISPONIBLE. No hay edición de precio, fecha o capacidad ni cancelación de salidas. La FK de Reservas referencia salidas_programadas.id.

La fecha de retorno y noches se calculan en Paquetes; no son campos requeridos por DV1. El precio contratado se mantiene congelado en Reservas. Desactivar proveedores/destinos no modifica automáticamente paquetes existentes. No duplicar entidades ni crear dependencias circulares.

## 3. Contrato Java compartido — DV1

DV1 implementa una clase concreta `@Service` denominada `DisponibilidadSalidaService`, sin interfaz adicional ni endpoint. Ambos módulos usan la misma clase. Firmas públicas acordadas:

```java
public long calcularCuposOcupados(Long salidaId, LocalDateTime ahora);

public DisponibilidadSalidaResponse consultar(Long salidaId, LocalDateTime ahora);
```

```java
public record DisponibilidadSalidaResponse(
    int cuposTotales,
    int cuposDisponibles,
    boolean permiteReservar
) {}
```

Las firmas son métodos de la clase, no código Java ejecutable aislado. El DTO y servicio se definen únicamente en el módulo propietario (DV1); DV3 los importa. `ahora` es obligatorio, obtenido de un Clock común America/Lima, una vez por operación; en escritura, después de adquirir bloqueos. No aceptar `ahora` del frontend.

| Método | Comportamiento |
|---|---|
| calcularCuposOcupados | Obtiene fecha de la salida y suma personas de reservas que ocupan según §4. Devuelve long. No filtra por publicación ni plazo de nuevas reservas. |
| consultar | Obtiene capacidad, fecha y estados; reutiliza la misma consulta de ocupación; devuelve disponibilidad y elegibilidad de nuevas reservas. |

Salida inexistente: excepción de recurso inexistente (404 en entrada HTTP correspondiente). Si datos incoherentes arrojan ocupación superior a capacidad, no ofrecer cupos: registrar incidencia, devolver disponibles=0 y permiteReservar=false; no alterar reservas ni capacidad. La validación de escritura compara ocupación real (long) y cantidad solicitada, sin desbordamiento de int. No reducir silenciosamente la ocupación real.

```mermaid
flowchart TD
    P[PaqueteServiceImpl] -->|consultar| D[DisponibilidadSalidaService]
    R[ReservaServiceImpl] -->|calcularCuposOcupados| D
    D --> RR[ReservaRepository]
    D --> SR[SalidaProgramadaRepository / datos Paquete]
```

No inyectar PaqueteService, ReservaService, PagoService ni Workflow en el servicio compartido. Puede usar consultas/proyecciones de repositorios. No escribe, no ejecuta scheduler y no abre REQUIRES_NEW. Participa en la transacción de entrada del consumidor (lecturas compuestas REPEATABLE_READ, escrituras READ_COMMITTED). Los métodos no sustituyen los bloqueos de escritura del consumidor.

## 4. Regla única de ocupación (sin cambio funcional)

Conservar exactamente Reservas v2.3 §4.1:

| Estado / condición | ¿Ocupa? |
|---|---|
| PENDIENTE o CONFIRMADA | Sí |
| OBSERVADA retenida | Sí |
| OBSERVADA con plazo original vigente | Sí |
| OBSERVADA cuyo plazo original es >= inicio del día de salida | Sí, incluso después del límite |
| OBSERVADA con 24 h agotadas antes de la salida y sin retención | No, incluso si scheduler aún no corrió |
| OBSERVADA inconsistente sin plazo | Sí, escalar para revisión |
| VENCIDA o CANCELADA | No |

Consulta de referencia ya establecida (no crear una segunda lógica):

```sql
SELECT COALESCE(SUM(cantidad_personas), 0)
FROM reservas
WHERE salida_id = :salidaId AND (
  estado IN ('PENDIENTE', 'CONFIRMADA') OR
  (estado = 'OBSERVADA' AND (
    requiere_revision_manual = TRUE OR
    fecha_vencimiento_correccion >= :limiteSalida OR
    fecha_vencimiento_correccion > :ahora OR
    fecha_vencimiento_correccion IS NULL
  ))
);
```

`:limiteSalida = fechaSalida.atStartOfDay()` y `:ahora` corresponden a Lima. `fecha_vencimiento_correccion` es el plazo original (24 h), no el efectivo. El límite por salida gana en igualdad; una observada cuyo plazo ordinario expiró antes de la salida no vuelve a ocupar cupos. Nunca esperar a que el scheduler persista VENCIDA para liberar la ocupación ordinaria agotada. No consultar estados de Pagos para este cálculo.

`cuposDisponibles = max(0, cuposTotales - cuposOcupados)` (máximo cero solo como defensa frente a datos inconsistentes). No almacenar este valor, no actualizar contadores.

### 4.1 Elegibilidad de nuevas reservas

`permiteReservar` es true exactamente cuando el paquete está PUBLICADO, salida DISPONIBLE, fecha actual de Lima <= fechaSalida.minusDays(2), y cuposDisponibles > 0. Este indicador no garantiza que haya capacidad para el número de personas solicitado ni que el precio mostrado siga vigente.

Ejemplo: salida 12/12/2026, última fecha reservable 10/12/2026 inclusive. Desde 11/12 el indicador es false aunque queden cupos. Paquetes muestra las salidas futuras DISPONIBLE, incluyendo agotadas y cerradas; no muestra salidas del día actual, pasadas o canceladas. Un paquete publicado sin salidas futuras permanece visible. La administración puede consultar todas las salidas.

Para crear una reserva, DV1 revalida el mismo plazo y estados bajo bloqueo, precio consultado, cantidad positiva y capacidad suficiente usando calcularCuposOcupados. Si alguna condición cambia, aplicar los errores 409 existentes. No limitar las revisiones/reenvíos de reservas existentes por desactivación comercial; mantienen sus propias reglas.

## 5. Bloqueos y transacciones

Se concreta la opción de bloqueo adicional del paquete prevista en contrato v1.7 §5.1.

```mermaid
flowchart LR
    A[Paquete] --> B[SalidaProgramada] --> C[Reserva] --> D[Pago] --> E[Comprobante]
```

Usar PESSIMISTIC_WRITE y adquirir solo los bloqueos requeridos, nunca invertir el orden. El bloqueo de Paquete es obligatorio para creación de reserva, desactivación y agregar salida; no hace falta para revisión/retención/vencimiento de reservas existentes, que conservan su orden Salida -> Reserva -> Pago -> Comprobante cuando corresponda. Ninguna de esas operaciones debe adquirir después un bloqueo de Paquete. Las escrituras usan READ_COMMITTED en una única transacción.

### 5.1 Creación de reserva — DV1

No cambiar la firma `ReservaService.bloquearSalidaParaCreacion(Long salidaId)` del contrato v1.7. Precisar su implementación:

1. Resolver el ID del paquete desde la salida mediante lectura escalar/proyección sin bloquear ni cargar anticipadamente entidades desactualizadas.
2. Bloquear la fila de Paquete.
3. Bloquear la fila de Salida, verificar que pertenezca al paquete y releer estado, capacidad y fecha. No depender de un JOIN con bloqueo implícito de orden desconocido.
4. El Workflow obtiene ahora después del bloqueo, como ya exige el contrato.
5. `crearPendiente` relee datos bajo bloqueo, valida PUBLICADO, DISPONIBLE, plazo, precio consultado y capacidad con el servicio compartido. Registrar reserva y continuar con Pago dentro de la transacción existente.

Si la consulta inicial no encuentra la salida, devolver el error de recurso correspondiente. El paquete y salida no pueden eliminarse ni reasignarse en este Sprint. Si se implementan esas operaciones posteriormente, deberán respetar el mismo orden y revisar integridad histórica.

### 5.2 Desactivación y nuevas salidas — DV3

- Desactivar: bloquear Paquete, releer PUBLICADO y cambiar a INACTIVO. No bloquear ni modificar reservas, pagos o salidas. Si creación de reserva obtuvo primero el lock, puede finalizar; si desactivación obtuvo primero el lock y confirmó, la nueva reserva debe rechazar con 409. En ambos casos las reservas existentes siguen válidas.
- Agregar salida: bloquear Paquete, validar PUBLICADO, fecha mínima hoy+2, cupos >0 y unicidad de fecha; persistir DISPONIBLE. UNIQUE(paquete_id, fecha_salida) protege duplicados. No editar salidas ya registradas.
- Las consultas de catálogo no toman bloqueos de escritura; son informativas. Usar lectura coherente y revalidar al reservar. No bloquear toda la tabla ni mantener locks durante la interacción del usuario.

## 6. Entrega coordinada y migraciones

1. DV3 y DV1 confirman nombres, tipos de ID y clases reales; publicar en develop las entidades/enums y los repositorios necesarios de Paquetes/Salidas. Acordar y publicar las firmas del servicio compartido, sin duplicar tipos.
2. Reservar números de migración Flyway libres: dependencias existentes (Destino, Servicio, Proveedor, asociación) -> cuatro tablas de Paquetes -> reservas -> reserva_decisiones/pagos -> pago_comprobantes. Mantener orden ya acordado entre DV1 y DV2; no editar migraciones aplicadas. Si se numeraron antes de conocer Paquetes, revisar historial real y acordar integración antes de ejecutar en entorno común.
3. DV1 implementa consulta única, servicio y bloqueo de creación; DV3 implementa catálogo y operaciones de Paquetes; ambos hacen merge y prueban sobre la misma base. DV2 conserva las firmas y puede seguir trabajando en sus tareas. El contexto Spring integrado requiere implementación real de los servicios; no introducir beans productivos ficticios. Mocks solo en tests.
4. Actualizar el tablero de tareas con esta adenda; compartirla con DV1/DV3 y avisar a DV2 del orden global. No sustituir la documentación vigente ni ampliar alcance funcional.

## 7. Pruebas de integración mínimas

| Prueba | Resultado |
|---|---|
| 15 cupos, 3 confirmados + 2 pendientes + 4 observados vigentes | 6 disponibles en catálogo y validación de Reserva |
| Observada ordinaria expirada antes de salida, scheduler tardío | Libera inmediatamente en ambos módulos |
| Observada retenida o plazo original >= día salida | Mantiene ocupación; igualdad incluida |
| Observada sin plazo inconsistente | Conserva ocupación, escalar |
| Plazo último día permitido / día siguiente | permiteReservar true si resto válido / false |
| Dos solicitudes por último cupo | Una registra, la otra 409; sin sobreventa |
| Reserva gana lock de paquete antes de desactivación | Reserva válida si cumple condiciones; desactivación posterior no la altera |
| Desactivación gana lock y confirma antes de creación | Nueva reserva 409, sin pago ni archivo persistidos |
| Revisión de pago de reserva previa de paquete inactivo | Continúa según reglas de Reservas/Pagos |
| Dos altas concurrentes con misma fecha | Una 201; otra 409 |
| Fallo de creación de reserva/pago | Rollback, cupos no ocupados, compensación de archivo según contrato existente |

Usar Clock fijo en Lima, JUnit/Mockito para reglas y MySQL real para verificar locks, aislamiento, FK, UNIQUE y rollback. Las pruebas no han sido ejecutadas en el repositorio real.

## 8. Pendientes técnicos de ratificación

- Confirmar estructura real de `proveedor_servicios`, entidades de Paquetes, campos de fecha/capacidad/precio, números Flyway y Clock compartido.
- Confirmar que el repositorio permite bloquear Paquete y Salida en orden sin locks implícitos; validar contra MySQL real. No asumir que un JOIN con FOR UPDATE cumple el orden.
- La firma y DTO del servicio compartido fueron aprobados; los detalles de repositorio/locks descritos concretan el acuerdo, sujetos a verificación por DV1/DV3. El PO no necesita implementar código.

**Conclusión:** Reservas conserva su contrato funcional y técnico entregado; Paquetes consume una única fuente de ocupación y coordina únicamente las escrituras que afectan nuevas reservas. Esta adenda cierra el acuerdo documental, no certifica una implementación todavía no inspeccionada.
