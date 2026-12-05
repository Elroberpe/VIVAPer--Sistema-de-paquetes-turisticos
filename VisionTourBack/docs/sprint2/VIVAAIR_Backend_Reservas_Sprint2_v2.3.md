# VIVAAIR | Especificación técnica del Backend de Reservas — DV1

**Sprint 2 · MVP · Versión 2.3 · Responsable: DV1**

**Stack:** Java, Spring Boot, Spring Security + JWT, Spring Data JPA, MySQL, Flyway.

**Referencias:** Gestión de Reservas y Pagos v1.9 y Contrato técnico de integración v1.7.

**Cambio de versión:** se retira el indicador de urgencia del Sprint 2 y se posterga la pantalla de imágenes históricas al Sprint 3. Se mantienen el modelo de datos, las firmas de servicios, los endpoints y las reglas de corrección, retención y resolución.

> Implementar solo lo necesario para el MVP académico. Los contratos técnicos compartidos aquí son una propuesta que DV1 y DV2 deben ratificar antes de programar la integración. No se ha inspeccionado el repositorio real.

## Guía rápida de lectura

| Sección | Qué encontrarás |
|---|---|
| 1. Alcance | Qué debes implementar y qué corresponde a DV2. |
| 2. Flujo y reglas | Estados y comportamiento de la reserva. |
| 3. Datos | Las dos tablas, sus campos y migraciones. |
| 4. Lógica de negocio | Cupos, retención, plazos, scheduler y transacciones. |
| 5. API | Endpoints, DTOs y respuestas. |
| 6. Integración | Servicios compartidos y organización del código. |
| 7. Entrega | Orden de trabajo y pruebas. |

---

### Caso práctico que usaremos

| Dato | Valor de ejemplo |
|---|---|
| Paquete | Machu Picchu Clásico |
| Reserva / salida | 51 / 10 |
| Fecha de salida | 28/12/2026 |
| Personas y precio | 2 × S/ 400 = S/ 800 |
| Cupos antes de reservar | 15 |
| Método inicial | YAPE |

El cliente paga fuera del sistema y envía su comprobante el 25/12 a las 09:00. Al registrar la reserva quedan 13 cupos disponibles (si no hay otras reservas). Los IDs, fechas y referencias son ficticios y sirven para explicar la implementación.

---

## 1. Alcance y responsabilidades

### 1.0. Definición y objetivo del módulo

**Definición:** administra las solicitudes de reserva de clientes para las salidas turísticas programadas, desde su registro hasta su confirmación, vencimiento o cancelación excepcional.

**Objetivo:** garantizar que cada reserva respete el precio vigente al registrarse, la capacidad disponible y los plazos, sin sobreventa ni cambios de estado inconsistentes.

**Alcance del Sprint 2:** registro, consultas, control de cupos, estados, corrección, retención, vencimiento y registro mínimo de decisiones. DV1 también implementa el coordinador de escrituras integradas, revisado por DV2. El alcance excluido se detalla en 1.2.

**Ejemplo:** si una salida tiene 15 cupos libres y se registra una reserva de 2 personas, el módulo calcula 13 cupos libres. Si falla el registro integrado del pago, no queda reserva y los 15 cupos siguen disponibles.

### 1.1. División del trabajo

| DV1 — Reservas | DV2 — Pagos (no implementar en DV1) |
|---|---|
| Crear, listar y consultar reservas. | Crear pago y validar/guardar comprobante. |
| Validar salida, precio y cupos. | Consultar, observar y aprobar comprobantes. |
| Gestionar estados, plazos, retención y vencimiento. | Gestionar reenvío y revisión financiera excepcional. |
| Registrar decisiones mínimas. | Conservar versiones, revisores y abonos verificados sin reutilización. |

Ambos utilizan el mismo backend y base de datos. DV1 no modifica directamente las tablas de Pagos.

### 1.2. Fuera del alcance

- Devoluciones, incluido su registro: Sprint 3.
- Indicador de urgencia y pantalla de imágenes históricas: Sprint 3. Se conserva la revisión manual, el historial administrativo y la consulta de imagen por versión.
- Pre-reservas y cancelación por el cliente.
- Notificaciones y auditoría avanzada.

---

## 2. Flujo y reglas de Reserva

### 2.1. Flujo principal

Consultar el flujo y los estados conjuntos en el documento funcional v1.9. La retención es un indicador, no un estado. Todos los comprobantes se revisan manualmente; solo los casos excepcionales se retienen. Un reenvío válido conserva la retención previa.

### 2.2. Reglas de negocio

**Creación de reservas**

| Regla | Comportamiento obligatorio |
|---|---|
| Creación | CLIENTE autenticado, salida `DISPONIBLE`, paquete `PUBLICADO`, personas positivas y comprobante obligatorio. |
| Fecha | Hasta el segundo día calendario anterior inclusive, zona `America/Lima`. Para salir el 28, último día de reserva: 26. |
| Precio | Comparar `precioUnitarioConsultado` con precio vigente; si cambió, 409. Calcular total en servidor y congelar ambos importes. |
| Cupos | Cada persona ocupa un cupo. Validar y crear bajo bloqueo, en transacción con Pago. |

**Revisión del comprobante**

| Regla | Comportamiento obligatorio |
|---|---|
| Primera observación antes de salida | Guardar fecha de observación + 24 h; el límite efectivo es el menor entre ese plazo y el inicio del día de salida. Si ADMIN marca posible abono, activar retención en la misma operación. |
| Reenvío | Solo propietario, `OBSERVADA/RECHAZADO`, `reenvioUtilizado=false` y antes del plazo y la salida. Vuelve a `PENDIENTE/EN_REVISION`, marca `reenvioUtilizado=true`, conserva retención y limpia plazo. |
| Segundo rechazo | `OBSERVADA/RECHAZADO`, retención automática, sin nuevo plazo. |
| Confirmación | Antes del inicio del día de salida, abono completo y no reutilizado verificado por DV2. Si retenida, usar resolución excepcional justificada. |

**Casos excepcionales**

| Regla | Comportamiento obligatorio |
|---|---|
| Retención | Solo reserva abierta que aún ocupa cupos. ADMIN puede marcarla al observar o después mediante `/retener`, con motivo. El sistema la activa en segundo rechazo o al alcanzar la salida cuando corresponda. No desmarcar de forma independiente. |
| Cierre excepcional | Si ADMIN verifica que no se recibió ningún dinero correspondiente a la reserva (ni parcial ni excedente): `CANCELADA/RECHAZADO`. Si hay dudas o dinero recibido sin servicio: mantener retenida para Sprint 3. |

### 2.3. Estados de la reserva

```java
public enum EstadoReserva { PENDIENTE, OBSERVADA, CONFIRMADA, VENCIDA, CANCELADA }
```

| Estado | Significado |
|---|---|
| `PENDIENTE` | Pago en revisión. |
| `OBSERVADA` | Comprobante rechazado; corrección o atención excepcional. |
| `CONFIRMADA` | Pago verificado. |
| `VENCIDA` | Corrección ordinaria no realizada a tiempo. |
| `CANCELADA` | Cierre excepcional sin abono. |

Los tres últimos son estados finales para el Sprint 2: no reabrir ni editar. Confirmar o cancelar limpia la retención y el plazo.

### 2.4. Condiciones relacionadas con otros módulos

- Desactivar un paquete no altera reservas previas.
- No modificar la fecha de una salida con reservas asociadas durante el Sprint 2. Coordinar esta restricción con Paquetes, porque el cálculo de plazos depende de ella.
- Si un cliente ya pagó y no logra reservar, o se descubre un abono después del vencimiento, orientar al canal oficial de la agencia. No crear reservas inválidas ni tickets.

---

## 3. Modelo de datos (DV1)

```mermaid
erDiagram
    USUARIOS ||--o{ RESERVAS : cliente
    SALIDAS_PROGRAMADAS ||--o{ RESERVAS : salida
    RESERVAS ||--o{ RESERVA_DECISIONES : historial
    RESERVAS ||--|| PAGOS : pago
    PAGOS ||--|{ PAGO_COMPROBANTES : versiones
```

DV1 crea solo `reservas` y `reserva_decisiones`. Las otras tablas son existentes o de DV2; el máximo de comprobantes es dos.

### 3.1. `reservas`

| Columna | Tipo MySQL | Restricción |
|---|---|---|
| id | BIGINT | PK, AUTO_INCREMENT |
| cliente_id | BIGINT | FK usuario, NOT NULL |
| salida_id | BIGINT | FK salida, NOT NULL |
| cantidad_personas | INT | NOT NULL, > 0 |
| precio_unitario | DECIMAL(10,2) | NOT NULL, > 0 |
| precio_total | DECIMAL(12,2) | NOT NULL, > 0 |
| estado | VARCHAR(20) | NOT NULL, enum |
| fecha_reserva | DATETIME | NOT NULL |
| fecha_vencimiento_correccion | DATETIME | NULL si no hay plazo; guarda el plazo original de 24 h |
| reenvio_utilizado | BOOLEAN | NOT NULL, DEFAULT false |
| requiere_revision_manual | BOOLEAN | NOT NULL, DEFAULT false |

**Solo 11 campos.**

| Campo de control | Para qué sirve |
|---|---|
| `fecha_vencimiento_correccion` | Conserva el plazo original de 24 h; el límite efectivo se calcula con la salida. |
| `reenvio_utilizado` | Controla el único reenvío permitido. |
| `requiere_revision_manual` | Evita la liberación automática de cupos en casos excepcionales. |

**No almacenar en esta tabla:**

- Causa del límite: se calcula comparando el plazo original con la fecha de salida.
- Motivo de retención: se guarda en `reserva_decisiones`.
- Método de pago, archivos ni datos bancarios.

Una reserva `OBSERVADA` sin plazo solo es válida si está retenida.

**Mapeo Java:** usar `BigDecimal`, `LocalDateTime`, boolean y enums con `@Enumerated(EnumType.STRING)`. Reutilizar Usuario y Salida existentes.

#### Ejemplo: evolución de los campos

| Ejemplo: salida el 28/12 | Estado | Plazo original guardado | Reenvío utilizado | Revisión manual |
|---|---|---|---|---|
| Creación | PENDIENTE | NULL | false | false |
| Primera observación el 25/12 10:00 | OBSERVADA | 26/12 10:00 | false | false |
| Reenvío dentro del plazo | PENDIENTE | NULL | true | false |
| Segundo rechazo | OBSERVADA | NULL | true | true |

Si en la primera observación ADMIN marca retención por un posible abono, el indicador pasa a true desde ese momento; si luego hay reenvío, se conserva true.

Índices: `(salida_id, estado)`, `(cliente_id, fecha_reserva)`, `(estado, fecha_vencimiento_correccion)`.

**Ejemplo de una fila realista en `reservas` (después del segundo rechazo):**

| Campo | Valor |
|---|---|
| id / cliente_id / salida_id | 51 / 7 / 10 |
| cantidad_personas | 2 |
| precio_unitario / precio_total | 400.00 / 800.00 |
| estado | OBSERVADA |
| fecha_reserva | 2026-12-25 09:00:00 |
| fecha_vencimiento_correccion | NULL |
| reenvio_utilizado | true |
| requiere_revision_manual | true |

**Interpretación:** el cliente ya agotó su único reenvío. No se libera el cupo automáticamente.

### 3.2. `reserva_decisiones` — historial mínimo

| Columna | Tipo MySQL | Restricción |
|---|---|---|
| id | BIGINT | PK, AUTO_INCREMENT |
| reserva_id | BIGINT | FK reservas, NOT NULL |
| actor_id | BIGINT | FK usuario, NULL solo si sistema |
| accion | VARCHAR(30) | NOT NULL |
| motivo | VARCHAR(500) | NULL cuando no corresponda |
| fecha | DATETIME | NOT NULL |

```java
public enum AccionReserva {
    RETENCION, CONFIRMACION, CANCELACION, VENCIMIENTO
}
```

**Solo 6 campos.** El historial conserva qué acción se tomó, quién la ejecutó, por qué y cuándo. No registra el estado de la reserva antes ni después de la decisión; `reservas.estado` conserva el estado actual.

#### Cuándo registrar una decisión

- Registrar solo las cuatro acciones del enum, dentro de la misma transacción que la reserva.
- Una retención puede conservar el mismo estado. No repetir una retención ya aplicada.
- Motivo obligatorio en retención y resolución excepcional; opcional (NULL) en confirmación ordinaria. En vencimiento o retención automática, usar un motivo de sistema.
- No registrar observaciones ni reenvíos: DV2 conserva las revisiones. Excepción: registrar `RETENCION` si se activa por primera vez al observar.

#### Cómo consultar el motivo de retención

Consultar la última decisión `RETENCION` por fecha e ID para mostrar el motivo actual a ADMIN. No duplicarlo en `reservas`.

**Índice:** `(reserva_id, fecha, id)`.

No utilizar UUID, tablas de eventos, historial de cada campo ni endpoint de edición.

**Ejemplo de historial:** el 26/12 a las 15:00 el ADMIN 3 rechaza la segunda imagen. DV1 registra una decisión en la misma transacción.

| Campo | Valor |
|---|---|
| reserva_id / actor_id | 51 / 3 |
| accion | RETENCION |
| motivo | Segundo comprobante rechazado |
| fecha | 2026-12-26 15:00:00 |

El motivo se consulta aquí, no en una columna adicional de `reservas`.

### 3.3. Migraciones Flyway

**Orden:** primero DV1 crea `reservas` y `reserva_decisiones`; después DV2 crea `pagos` y `pago_comprobantes`.

Antes de escribir SQL:

- Confirmar nombres de tablas, claves foráneas y números de migración reales.
- Aplicar restricciones del modelo en SQL y Service.
- Si ya existe una migración aplicada, crear otra; no editar la anterior.

**Solo si ya existe el modelo anterior en la BD:**

1. Migrar el contador 0/1 al booleano.
2. Preservar los motivos de retención en el historial.
3. Recuperar el plazo original desde la primera observación si antes se guardó el límite recortado.
4. Verificar la conversión antes de eliminar datos y revisar los registros previos antes de activar vencimientos.
5. Si ya existe el historial de 8 campos, revisar y respaldar las columnas de estados históricos antes de retirarlas mediante una nueva migración. Conservar los seis campos restantes de cada decisión.

---

## 4. Cupos, plazos y concurrencia

### 4.1. Disponibilidad

`disponibles = cuposTotales - SUM(cantidadPersonas de reservas que ocupan)`.

| Reserva | ¿Ocupa? |
|---|---|
| PENDIENTE o CONFIRMADA | Sí |
| OBSERVADA con retención | Sí |
| OBSERVADA con plazo vigente | Sí |
| OBSERVADA cuyo plazo original es igual o posterior al inicio del día de salida | Sí, incluso después del límite |
| OBSERVADA con 24 h agotadas antes de salida y sin retención | No, incluso antes del scheduler |
| VENCIDA o CANCELADA | No |

**Ejemplo:** 15 cupos totales − 3 confirmados − 2 pendientes − 4 observados vigentes = 6 disponibles.

Usar una única fuente de disponibilidad también en la consulta de salidas. No mantener contadores independientes. Adaptar al modelo existente de Paquetes/Salidas.

#### Consulta SQL de referencia

- `:limiteSalida`: fecha de salida a las 00:00 en Lima.
- Datos inconsistentes sin plazo: conservar cupos y revisar.
- Si se consultan varias salidas, usar el límite de cada una.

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

### 4.2. Transacciones y dependencia de Paquetes

El orden de bloqueos, aislamiento y transacción compartida se define en el contrato v1.7, sección 5. DV1 bloquea la salida antes de consultar ocupación; luego relee precio, estado, publicación y fecha bajo bloqueo.

| Dato que necesita DV1 | Fuente a verificar en el repositorio |
|---|---|
| Precio vigente y PUBLICADO | Paquete o su tarifa por salida, según modelo real |
| Fecha, DISPONIBLE, capacidad total | Salida programada |
| Cupos ocupados | Consulta única de Reservas (4.1) |

**Antes de programar:** acordar clases y campos reales con el responsable de Paquetes. La consulta pública de disponibilidad debe reutilizar la misma regla de ocupación; si se requiere un método compartido, DV1 es su propietario y se acuerda su firma real con Paquetes. No mantener contadores independientes. No cambiar fecha de salida con reservas; no reducir capacidad por debajo de ocupación efectiva. Cambios de precio, capacidad, fecha o estado respetan los bloqueos comunes. La forma de integrar con Paquetes no se certifica sin revisar su código.

Ejemplo: de 15 cupos, una reserva por 2 deja 13 tanto en Reservas como en Paquetes. Si queda un único cupo, la primera solicitud válida confirma su registro; la segunda espera, recalcula y recibe 409. Si la primera falla, no consume el cupo.

### 4.3. Plazo de corrección

#### Cálculo del límite

Usar `Clock` inyectado, zona Lima y precisión de segundos para guardar y comparar fechas. No confiar en fechas del cliente.

```java
LocalDateTime limiteSalida = fechaSalida.atStartOfDay();
// Primera observación antes de salida (si no se usó reenvío):
reserva.setFechaVencimientoCorreccion(ahora.plusHours(24));

// Cuando existe plazo activo:
LocalDateTime plazo24h = reserva.getFechaVencimientoCorreccion();
boolean ordinario = plazo24h.isBefore(limiteSalida);
LocalDateTime limiteEfectivo = ordinario ? plazo24h : limiteSalida;
// Para reenviar: ahora.isBefore(limiteEfectivo)
```

No guardar `limiteEfectivo` como un campo adicional: calcularlo para validar el reenvío y mostrarlo al cliente. Si no existe plazo, no se permite reenviar.

| Salida 28/12 a las 00:00 | Plazo original en BD | Límite efectivo | Si no corrige y no estaba retenida |
|---|---|---|---|
| Observada el 26/12 14:00 | 27/12 14:00 | 27/12 14:00 | VENCIDA |
| Observada el 27/12 10:00 | 28/12 10:00 | 28/12 00:00 | Retención |
| Observada el 27/12 00:00 | 28/12 00:00 | 28/12 00:00 | Retención (igualdad) |

### 4.4. Scheduler de vencimientos

`ReservaVencimientoScheduler`: cada minuto configurable (propuesta). Consulta candidatos por lote de IDs, sin bloquear todas las filas. Invoca `ReservaService.procesarLimites(id)` en una transacción por reserva. Revalida bajo bloqueo de salida y reserva con hora capturada después del bloqueo.

**Candidatos** (predicados lógicos; adaptar a entidades reales):

- `OBSERVADA`, sin retención, plazo original no nulo, plazo anterior a inicio de salida y `ahora >= plazoOriginal`.
- `PENDIENTE` u `OBSERVADA`, sin retención, `ahora >= inicioSalida`.
- `OBSERVADA` retenida, plazo original no nulo y `ahora >= inicioSalida` (solo para limpiar plazo persistido).

```mermaid
flowchart TD
    A[Releer reserva bajo bloqueo] --> B{Abierta?}
    B -->|No| X[Sin cambios]
    B -->|Sí| C{Vencimiento ordinario sin retención?}
    C -->|Sí| D[VENCIDA y decisión única]
    C -->|No| E{Llegó día de salida?}
    E -->|Sí| F[Activar retención si nueva y limpiar plazo]
    E -->|No| X
```

1. **Vencimiento ordinario:** si las 24 h vencieron antes de salida y no existe retención, pasar a VENCIDA, limpiar plazo y registrar VENCIMIENTO. Pago queda RECHAZADO. Aplica incluso si el scheduler corre después de salida.
2. **Límite de salida:** si no correspondía vencimiento ordinario, retener reserva abierta y limpiar plazo persistido, incluso cuando ya estaba retenida. Registrar RETENCION solo al pasar de false a true.
3. **Retenida antes de salida:** no liberar cupos; al vencer su plazo ordinario no permite reenvío. Puede conservarse el plazo original en BD hasta salida o cierre.

Disponibilidad e indicadores aplican los límites inmediatamente, sin esperar al scheduler. Al alcanzar el límite, la API devuelve plazo null. No retener tarde una observada ordinaria que ya dejó de ocupar cupos. Una OBSERVADA sin plazo y sin retención es inconsistente: conservar cupos y escalar para revisión; no vencer automáticamente.

### 4.5. Activación de la retención administrativa

```mermaid
flowchart TD
    A[ADMIN observa comprobante] --> B{Segundo rechazo o salida alcanzada?}
    B -->|Sí| R[Activar retención automáticamente]
    B -->|No| C{ADMIN marca retención o ya estaba retenida?}
    C -->|Sí| R
    C -->|No| N[Observación normal: plazo de 24 h]
    R --> H[Conservar cupos y registrar RETENCION si es nueva]
    S[ADMIN retiene posteriormente] --> H
    T[Scheduler: llega salida sin vencimiento ordinario previo] --> H
```

#### Por el administrador

- Al observar un comprobante (formulario de DV2): motivo obligatorio y casilla de retención si existe un posible abono o inconsistencia.
- Después de observar: mediante el endpoint de DV1, si la reserva sigue abierta y ocupa cupos.

La casilla no permite desactivar una retención previa.

#### Por el sistema

| Situación | Resultado |
|---|---|
| Segundo comprobante rechazado | Retener. |
| Llega el día de salida con reserva `PENDIENTE` | Retener. |
| Corrección interrumpida por la salida (incluida igualdad) | Retener, salvo vencimiento ordinario previo. |
| Se observa al llegar o después de la salida | Retener sin abrir plazo. |

Ejemplo en el servicio de Reserva, dentro de la transacción coordinada con Pago (tras validar estado, permisos y elegibilidad):

```java
boolean retener = reserva.isRequiereRevisionManual()
        || retenerSolicitadoPorAdmin
        || reserva.isReenvioUtilizado()
        || !ahora.isBefore(limiteSalida);
// Solo cuando pasa de false a true: activar y registrar RETENCION.
// Si ADMIN observa: OBSERVADA / RECHAZADO en la misma transacción.
```

#### Plazo y registro de la decisión

| Caso | Plazo de corrección |
|---|---|
| Primera observación antes de salida | Abrir 24 h, incluso con retención. |
| Segundo rechazo o salida alcanzada | No abrir plazo. |

Al activar la retención, registrar el motivo en `reserva_decisiones`.

- Si la solicita ADMIN, guardar su motivo e ID.
- Si es automática por una observación, usar un motivo descriptivo (por ejemplo, «Segundo comprobante rechazado») y el ID del ADMIN.
- Si la origina el scheduler, usar un motivo de sistema y actor NULL.

#### Cómo se resuelve

La retención se conserva al reenviar. Solo se levanta al confirmar o cancelar.

DV2 verifica la situación financiera; DV1 registra `CONFIRMACION` o `CANCELACION`. Las devoluciones quedan fuera del Sprint 2.

---

## 5. Contratos API y DTOs

### 5.1. Endpoints de DV1

| Método y ruta | Permiso | Éxito |
|---|---|---|
| POST `/api/reservas` | CLIENTE | 201, detalle |
| GET `/api/reservas/mis-reservas` | CLIENTE | 200, página propia |
| GET `/api/reservas` | ADMIN | 200, página general |
| GET `/api/reservas/{id}` | Propietario o ADMIN | 200, detalle |
| PATCH `/api/reservas/{id}/retener` | ADMIN | 200, detalle ADMIN |

**Servicios que inyecta ReservaController:**

| Operación | Servicio y método de entrada |
|---|---|
| Crear | `ReservaPagoWorkflowService.crear(clienteId, datos, comprobante)` |
| Listar ADMIN | `ReservaConsultaService.listarAdministracion(adminId, estado, page, size)` |
| Listar propias | `ReservaConsultaService.listarPropias(clienteId, page, size)` |
| Detalle | `ReservaConsultaService.obtenerDetalle(id, actorId, esAdmin)` |
| Retener | `ReservaRetencionService.retener(id, adminId, datos)` |

El controller obtiene actor/rol del JWT, valida requests y devuelve HTTP. No ejecuta bloqueos ni transacciones. Firmas, retornos y transacciones: contrato v1.7, secciones 2.3 y 3.

### 5.2. Crear reserva

**Creación** (`multipart/form-data`): parte `datos` con `Content-Type: application/json`, parte `comprobante` con archivo obligatorio JPG/PNG/WEBP de hasta 5 MiB (5 × 1024 × 1024 bytes) (DV2 valida contenido real).

```json
{
  "salidaId": 10,
  "cantidadPersonas": 2,
  "precioUnitarioConsultado": 400.00,
  "metodoPago": "YAPE"
}
```

```java
public record CrearReservaRequest(
    @NotNull @Positive Long salidaId,
    @NotNull @Positive Integer cantidadPersonas,
    @NotNull @Positive @Digits(integer = 8, fraction = 2)
    BigDecimal precioUnitarioConsultado,
    @NotNull MetodoPago metodoPago
) {}
```

**Validaciones del backend:**

- `MetodoPago` y `EstadoPago` pertenecen a DV2.
- Obtener `clienteId` del JWT.
- Comparar precios con `compareTo`, no con `equals`.
- Calcular con el precio vigente y validar que el total cabe en DECIMAL.
- Nunca aceptar `precioTotal` ni `estado` del cliente.

**Ejemplo en Postman** (Body → form-data, con JWT de CLIENTE):

| Key | Tipo | Valor |
|---|---|---|
| datos | Texto, Content-Type `application/json` | JSON del ejemplo anterior |
| comprobante | File | yape.png |

Respuesta esperada: `201`, reserva 51, pago `EN_REVISION`, total S/ 800 y versión 1. Si el precio vigente es S/ 450 por persona, responde `409` y no crea registros. El cliente debe contactar a la agencia si ya pagó.

### 5.3. Listar y consultar reservas

| Parámetro | Regla |
|---|---|
| `page` | 0 por defecto; no negativo. |
| `size` | 10 por defecto; entre 1 y 100. |
| `estado` | Filtro opcional para ADMIN. |
| Orden | `fecha_reserva DESC, id DESC`. |

Respuesta: `content`, `page`, `size`, `totalElements`, `totalPages`. Una página vacía devuelve 200.

**Ejemplos de consulta:**

| Petición | Qué obtiene |
|---|---|
| `GET /api/reservas/mis-reservas?page=0&size=10` | CLIENTE 7 ve solo sus reservas. |
| `GET /api/reservas?estado=OBSERVADA` | ADMIN ve reservas observadas. |
| `GET /api/reservas/51` | CLIENTE 7 o ADMIN: detalle; otro cliente: 403. |

### 5.4. Retener una reserva — ADMIN

`PATCH /api/reservas/{id}/retener`

```json
{
  "motivo": "Posible abono recibido"
}
```

```java
public record RetenerReservaRequest(
    @NotBlank @Size(max = 500) String motivo
) {}
```

- El controller llama a `ReservaRetencionService.retener` mediante `retener(id, adminId, datos)`. El servicio bloquea salida/reserva, invoca `ReservaService.retenerReserva` y construye el detalle dentro de la misma transacción READ_COMMITTED. Ver contrato v1.7, sección 3.5.
- Devuelve `200` con el detalle ADMIN.
- No cambia el estado del pago ni reinicia el plazo o el indicador de reenvío.
- Devuelve `409` si ya está efectivamente retenida, no está abierta o no ocupa cupos. Para una retención por límite de salida aún no persistida, el scheduler o una resolución exitosa la materializa.

### 5.5. Endpoints de DV2 (solo referencia)

DV2 es propietario de consultar y reenviar comprobantes y de aprobar, observar y resolver. Consultar Pagos v2.3 y el contrato v1.7. DV1 recibe las llamadas del coordinador, nunca duplica los mappings. La casilla de retención recibida al observar no desactiva una retención anterior.

### 5.6. DTOs de respuesta

Los records exactos de resumen, detalle, página, historial ADMIN e indicadores, así como las firmas de consulta, son los de la sección 3 del contrato v1.7. DV1 los implementa una sola vez. Usar `detalleAdministrativo=null` para CLIENTE; nunca incluir información administrativa. Para ADMIN componer el historial financiero de DV2 y las decisiones de DV1. La resolución excepcional se obtiene de RETENCION seguida de CONFIRMACION/CANCELACION; no duplicarla en Pagos.

Ejemplo 201 para cliente:

```json
{
  "id": 51, "salidaId": 10,
  "paqueteNombre": "Machu Picchu Clásico",
  "fechaSalida": "2026-12-28", "cantidadPersonas": 2,
  "precioUnitario": 400.00, "precioTotal": 800.00,
  "estadoReserva": "PENDIENTE", "estadoPago": "EN_REVISION",
  "metodoPago": "YAPE", "numeroVersion": 1, "fechaReserva": "2026-12-25T09:00:00",
  "fechaVencimientoCorreccion": null,
  "reenvioUtilizado": false, "motivoObservacion": null,
  "requiereRevisionManual": false, "permiteReenvio": false,
  "resultadoCierre": null, "detalleAdministrativo": null
}
```

**Ejemplo de una decisión en `detalleAdministrativo.decisiones` (solo ADMIN):**

```json
{
  "accion": "RETENCION",
  "actorId": 3,
  "motivo": "Segundo comprobante rechazado",
  "fecha": "2026-12-26T15:00:00"
}
```

### 5.7. Indicadores de respuesta

**Resultado de cierre** (`resultadoCierre`)

| Estado | Valor |
|---|---|
| `CANCELADA` | `SIN_ABONO` |
| `VENCIDA` | `CORRECCION_VENCIDA` |
| Otros | `null` |

Para CANCELADA, mostrar motivo público fijo: «No se verificó ningún abono correspondiente a la reserva». Para VENCIDA, conservar motivo público de observación y resultado CORRECCION_VENCIDA. No incluir resultado de devolución.

**Plazo en API:** `fechaVencimientoCorreccion` muestra el límite efectivo, no necesariamente la fecha original de BD. NULL si no existe plazo activo o `ahora >= limiteEfectivo`; nunca ofrecer reenvío al alcanzar el límite.

**Revisión manual** (`requiereRevisionManual`)

Refleja la retención efectiva, incluida la llegada de la salida aún no persistida, salvo vencimiento ordinario previo.

**Permite reenvío** (`permiteReenvio`)

Solo para el CLIENTE propietario (ADMIN siempre false), si se cumplen todas estas condiciones:

- Reserva `OBSERVADA`, pago `RECHAZADO` y versión actual 1.
- `reenvioUtilizado=false`.
- Antes del plazo y de la salida.

La retención no impide el reenvío por sí sola.

El estado persistido puede seguir `OBSERVADA` hasta que corra el scheduler; los indicadores y cupos no esperan a este.

### 5.8. Errores y seguridad

| HTTP | Motivo |
|---|---|
| 400 | Datos inválidos, archivo faltante o motivo vacío |
| 401 / 403 | Sin JWT válido / rol o propiedad insuficiente |
| 404 | Recurso inexistente |
| 409 | Precio cambiado, falta de cupos, salida no elegible, plazo agotado, estado o versión incompatible |
| 413 / 415 | Archivo > 5 MiB / formato no admitido (DV2) |
| 500 | Error interno sin exponer detalles |

**Seguridad**

- Reutilizar Spring Security y GlobalExceptionHandler actuales.
- Verificar autorización también en Service.
- Nunca confiar en `actorId` del body.

**Códigos de negocio propuestos:** `PRECIO_CAMBIADO`, `CUPOS_INSUFICIENTES`, `SALIDA_NO_ELEGIBLE`, `PLAZO_RESERVA_CERRADO`.

El frontend orienta a la agencia si el cliente ya pagó.

---

## 6. Integración y organización del código

### 6.1. Contratos y arquitectura

El contrato v1.7, secciones 3–5, es la fuente única de firmas, DTOs compartidos y coordinación. DV1 implementa `ReservaService` (11 métodos), `ReservaServiceImpl`, `ReservaConsultaService`, `ReservaRetencionService`, el scheduler y el coordinador. Inyectar la interfaz y no `ReservaServiceImpl`. El servicio de dominio no inyecta PagoService.

| Componente | Objetivo y responsabilidad | Dependencias principales |
|---|---|---|
| `ReservaService` / `ReservaServiceImpl` | Aplicar las reglas de cupos, precio, estados, plazos y decisiones; validar acceso. | Repositorios de Reserva, datos de Usuarios y Paquetes/Salidas; no inyecta PagoService. |
| `ReservaConsultaService` | Componer listados, detalle e indicadores sin modificar las tablas. | ReservaService, PagoService y consultas de Reserva. |
| `ReservaRetencionService` | Ejecutar la retención administrativa y devolver el detalle en una sola transacción. | ReservaService, ReservaConsultaService, Clock. |
| `ReservaPagoWorkflowService` | Coordinar las cinco escrituras que modifican ambos dominios; no duplicar sus reglas. | ReservaService, PagoService, ReservaConsultaService, Clock. |
| `ReservaVencimientoScheduler` | Detectar candidatos y solicitar el procesamiento automático de límites. | Consulta de candidatos y ReservaService. |

**Ejemplo de selección:** crear una reserva usa el Workflow; consultar una reserva usa ReservaConsultaService; retenerla usa ReservaRetencionService. El scheduler invoca `procesarLimites` sin modificar Pagos.

Las consultas compuestas se leen en una transacción consistente según el contrato. Para aprobación o resolución, DV2 valida abono y versión; DV1 valida estado y límite, materializa retención efectiva cuando proceda y registra la decisión final con actor, motivo y fecha. Al confirmar/cancelar limpia el plazo y la retención. No duplica datos de revisión de comprobantes.

### 6.2. Ejemplo de interacción

```mermaid
sequenceDiagram
    participant W as Coordinador
    participant R as ReservaService
    participant P as PagoService
    W->>R: bloquearParaOperacion(51)
    W->>P: bloquearPago(51)
    W->>P: observarPago(...)
    W->>R: observarReserva(...)
    Note over W: Compone PagoRevisionResponse y commit
```

Si falla cualquiera de los servicios, se revierte la transacción. El motivo de observación es público. Un motivo interno para retención puede registrarse antes de observar, mediante `/retener` si aún es elegible.

### 6.3. Estructura de carpetas

```text
com.visiontour/                         # adaptar al paquete real
├── reserva/                            # DV1
│   ├── controller/ReservaController.java
│   ├── dto/                            # request y response
│   ├── entity/Reserva.java, ReservaDecision.java
│   ├── enums/EstadoReserva.java, AccionReserva.java
│   ├── repository/                     # Reserva y ReservaDecision
│   ├── service/
│   │   ├── ReservaService.java              # interfaz
│   │   ├── ReservaConsultaService.java      # clase
│   │   ├── ReservaRetencionService.java     # clase
│   │   └── impl/ReservaServiceImpl.java     # @Service
│   └── scheduler/ReservaVencimientoScheduler.java
├── pago/                               # DV2, no editar
└── workflow/ReservaPagoWorkflowService.java # DV1, revisión DV2
```

---

## 7. Entrega de DV1

### 7.1. Orden de implementación

| Orden | Tarea |
|---|---|
| 1 | Revisar Usuario, Salida, precio, JWT y Flyway; acordar contratos con DV2. |
| 2 | Publicar base compilable compartida (entidades, enums, interfaces, DTOs y migraciones necesarias). |
| 3 | Implementar repositorios, cupos, precio y creación; probar con mock de Pago. |
| 4 | Implementar estados, retención, historial mínimo y scheduler. |
| 5 | Implementar listados, detalle, seguridad e indicadores. |
| 6 | Integrar coordinador con DV2, probar juntos y abrir PR. |

### 7.2. Trabajo en paralelo

- Ramas: `feature/reservas` y `feature/pagos`, desde la rama compartida acordada.
- Fusionar primero la base contractual y las migraciones necesarias, sin esperar a que termine Reservas.
- Cada desarrollador modifica sus propios archivos. Coordinar cambios globales.
- Usar mocks de las interfaces en pruebas, nunca en producción. La base con interfaces puede compilar sin implementaciones, pero Spring necesita los beans reales para iniciar los consumidores. Ver sección 7 del contrato v1.7.

### 7.3. Pruebas mínimas de aceptación

| Caso | Resultado esperado |
|---|---|
| Crear válido / sin archivo / falla Pago o commit | 201 con precios y cupos correctos / error sin registros incompletos (compensación DV2). |
| Salida día 28: reservar 26, 27 y 28 | Solo 26 admisible, si demás requisitos se cumplen. |
| Precio cambió, salida no elegible o cupos insuficientes | 409; no crea registros. |
| Dos solicitudes por último cupo | Solo una crea; no sobreventa. |
| Listado y detalle con otros clientes | Solo dueño o ADMIN; sin datos privados. |
| Aprobar / repetir o versión incorrecta | CONFIRMADA/APROBADO / 409. |

**Corrección y vencimientos**

| Caso | Resultado esperado |
|---|---|
| Primera observación, reenvío válido / segundo reenvío | OBSERVADA con plazo, PENDIENTE con `reenvioUtilizado=true` / 409. |
| 24 h ordinarias agotadas, scheduler tardío incluso después de salida | Libera cupos desde el límite; termina VENCIDA, una decisión. |
| Límite por salida (incluida igualdad), pendiente al llegar salida o segundo rechazo | Retiene, no libera cupos; sin reenvío fuera de plazo. |
| Reenvío con retención y plazo vigente | Conserva retención; no duplica auditoría. |

**Retención y resolución**

| Caso | Resultado esperado |
|---|---|
| Retener al observar (casilla true), posteriormente o automático con casilla false | Activa indicador, conserva cupos y guarda una sola decisión con motivo. |
| Retención tardía o repetida; casilla false con retención previa | 409 para endpoint `/retener`; observar o reenviar no elimina retención previa. |
| Resolver retenida | Confirmar antes de salida o cancelar sin abono; con dudas o dinero sin servicio, conservar retención. |

**Integración y seguridad**

| Caso | Resultado esperado |
|---|---|
| Historial administrativo | Actor y motivo de decisiones disponibles solo ADMIN. |
| Reenvío, retención o resolución concurrente con scheduler | Una transición compatible; estados y cupos consistentes. |
| Desactivar paquete / intentar devolución o reabrir | No cambia historial; operación fuera de alcance no habilitada. |

**Herramientas de prueba:** JUnit/Mockito para reglas, `Clock` fijo para límites, MySQL real para bloqueo y concurrencia, y pruebas conjuntas para transacciones Reserva/Pago.

### 7.4. Definition of Done

- [ ] Cinco endpoints DV1 verificados.
- [ ] Modelo de 11 campos en reservas y 6 en reserva_decisiones, con dos enums de dominio implementados.
- [ ] Migraciones aplicadas.
- [ ] Reglas y pruebas aprobadas.
- [ ] PR revisado, sin duplicar código de DV2.

### 7.5. Acuerdos pendientes antes de integrar

Usar la checklist de la sección 7 del contrato v1.7. DV1 debe confirmar especialmente las entidades reales de Usuario y Paquetes/Salidas, la fuente de disponibilidad y las migraciones existentes. El PO proporciona el canal oficial de atención.

> No se han inspeccionado el repositorio ni ejecutado pruebas del backend. Esta es una especificación para implementar.
