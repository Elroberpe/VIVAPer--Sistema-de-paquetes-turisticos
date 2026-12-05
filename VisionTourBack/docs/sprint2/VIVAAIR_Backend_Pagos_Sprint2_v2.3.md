# VIVAAIR | Especificación técnica del Backend de Pagos — DV2

**Sprint 2 · MVP · Versión 2.3 · Responsable: DV2**

**Stack:** Java, Spring Boot, Spring Security + JWT, Spring Data JPA, MySQL y Flyway.

**Referencias:** Gestión funcional de Reservas y Pagos v1.9, Backend de Reservas — DV1 v2.3 y Contrato técnico de integración v1.7.

**Cambio de versión:** se retira el indicador de urgencia del Sprint 2 y se posterga la pantalla de imágenes históricas al Sprint 3. Se mantienen el modelo de datos, las firmas de servicios, los endpoints y las reglas de corrección, retención y resolución.

> Implementar únicamente lo necesario para el MVP académico. Los contratos nuevos de Pagos son propuestas para ratificar con DV1 antes de integrar; no se ha inspeccionado el repositorio real.

## Guía de lectura

| Sección | Contenido |
|---|---|
| 1 | Alcance y responsabilidades |
| 2 | Flujo y reglas de negocio |
| 3 | Modelo de datos |
| 4 | Lógica de pagos y seguridad de archivos |
| 5 | Endpoints y DTOs |
| 6 | Integración y organización del código |
| 7 | Orden de implementación y pruebas |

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

**Definición:** administra el pago asociado a cada reserva turística y los comprobantes que el cliente presenta para demostrar un abono efectuado fuera del sistema.

**Objetivo:** facilitar que ADMIN verifique el dinero recibido, registre su decisión, preserve el historial de comprobantes y evite aplicar un mismo movimiento a dos reservas.

**Alcance del Sprint 2:** registro inicial integrado, consulta privada, observación, un reenvío, aprobación y resolución financiera excepcional. DV2 no administra cupos ni plazos de reserva. El alcance excluido se detalla en 1.2.

**Ejemplo:** para una reserva de S/ 800, ADMIN verifica el movimiento real por S/ 800 y su referencia única. DV2 aprueba el pago y el coordinador confirma la reserva con DV1. Una imagen por sí sola no demuestra el abono.

### 1.1. División del trabajo

| DV2 — Pagos (implementar) | DV1 — Reservas (no duplicar) |
|---|---|
| Registrar el pago inicial. | Crear reservas y calcular precios. |
| Validar, guardar y consultar imágenes. | Validar salidas y controlar cupos. |
| Aprobar, observar y gestionar el reenvío. | Cambiar estados, plazo y reenvío utilizado. |
| Verificar abonos y evitar su reutilización. | Retener, vencer y liberar cupos. |
| Resolver financieramente casos excepcionales. | Registrar decisiones de reserva. |

Ambos trabajan en el mismo backend y base de datos. El pago se realiza fuera del sistema; ADMIN comprueba los movimientos reales de la agencia.

### 1.2. Fuera de alcance

- Devoluciones, incluso su registro: Sprint 3. `DEVUELTO` no tiene transición ni endpoint.
- Pantalla de imágenes históricas: Sprint 3 (frontend). El almacenamiento de ambas versiones, su historial de revisión y la lectura autorizada por versión siguen en Sprint 2.
- Pasarelas, pagos automáticos, cuotas, adelantos, facturación, conciliación bancaria automática y auditoría avanzada.
- DV2 no implementa el scheduler ni un CRUD genérico de pagos.

---

## 2. Flujo y reglas de negocio

### 2.1. Flujo principal

El flujo compartido está en el documento funcional v1.9. DV2 crea un Pago por Reserva, conserva hasta dos comprobantes y revisa el movimiento real. La reserva y el pago se modifican juntos por el coordinador.

### 2.2. Estados

```java
public enum MetodoPago { YAPE, PLIN, TRANSFERENCIA }
public enum EstadoPago { EN_REVISION, RECHAZADO, APROBADO, DEVUELTO }
public enum EstadoComprobante { EN_REVISION, RECHAZADO, APROBADO }
```

| Acción | Pago | Reserva (DV1) |
|---|---|---|
| Crear | EN_REVISION | PENDIENTE |
| Aprobar | APROBADO | CONFIRMADA |
| Observar | RECHAZADO | OBSERVADA |
| Reenviar | EN_REVISION | PENDIENTE |
| Vencimiento ordinario | RECHAZADO (sin cambio) | VENCIDA |
| Cancelar excepcionalmente sin abono | RECHAZADO | CANCELADA |

El estado del comprobante actual coincide con el del pago durante Sprint 2. Un pago aprobado no se edita; no hay reapertura de reservas finales.

### 2.3. Reglas indispensables

| Regla | Comportamiento |
|---|---|
| Pago inicial | Un pago por reserva, por el total calculado por DV1; comprobante obligatorio. |
| Revisión | Solo ADMIN; una imagen no demuestra el ingreso del dinero. |
| Observación | Motivo obligatorio, máximo 500 caracteres; casilla opcional de retención. |
| Corrección | Solo propietario, una vez, antes de las 24 h o del inicio del día de salida, lo primero que ocurra. DV1 valida el plazo. |
| Historial | Máximo dos archivos; conservar método y revisión de cada versión. |
| Retención | Segundo rechazo automático; también por solicitud de ADMIN o por límite de salida según DV1. No elimina un reenvío todavía válido. |
| Abono verificado | Importe total exacto y movimiento no reutilizado. |
| Cierre excepcional | Confirmar antes de salida o cancelar solo si se verifica que no hubo ningún abono correspondiente a la reserva. Si hay dudas o dinero recibido sin servicio, conservar retención. |

El cierre de nuevas reservas (dos días calendario antes) no impide revisar una existente antes del límite operativo. No confirmar ni reenviar desde las 00:00 del día de salida, hora de Lima.

---

## 3. Modelo de datos — DV2

```mermaid
erDiagram
    RESERVAS ||--|| PAGOS : tiene
    PAGOS ||--|{ PAGO_COMPROBANTES : versiones
    USUARIOS o|--o{ PAGO_COMPROBANTES : primera_revision
```

DV2 crea únicamente `pagos` y `pago_comprobantes`. El máximo de dos versiones se controla con restricción y lógica de negocio.

### 3.1. Tabla `pagos` — 5 campos

| Campo | Tipo MySQL | Restricción / uso |
|---|---|---|
| id | BIGINT | PK, AUTO_INCREMENT |
| reserva_id | BIGINT | FK reservas, UNIQUE, NOT NULL |
| estado | VARCHAR(20) | Enum, NOT NULL |
| cuenta_receptora | VARCHAR(30) | NULL hasta aprobación; alias estable de cuenta real de la agencia |
| referencia_operacion | VARCHAR(100) | NULL hasta aprobación; referencia inequívoca del movimiento |

**Restricciones:** `UNIQUE(reserva_id)` y `UNIQUE(cuenta_receptora, referencia_operacion)`. Las dos columnas del abono son NULL juntas hasta aprobar y se completan juntas al aprobar. No editar pagos aprobados. MySQL permite varios NULL en un índice único. El alias de cuenta se elige de valores predefinidos validados por backend (`CuentaReceptora`, enum de DV2, acordar valores reales con la agencia; BCP_01 es ilustrativo).

Ejemplo (tres reservas distintas):

| id | reserva_id | estado | cuenta_receptora | referencia_operacion |
|---|---|---|---|---|
| 80 | 51 | APROBADO | BCP_01 | 009821 |
| 81 | 52 | EN_REVISION | NULL | NULL |
| 82 | 53 | RECHAZADO | NULL | NULL |

### 3.2. Tabla `pago_comprobantes` — 10 campos

| Campo | Tipo MySQL | Restricción / uso |
|---|---|---|
| id | BIGINT | PK, AUTO_INCREMENT |
| pago_id | BIGINT | FK pagos, NOT NULL |
| numero_version | TINYINT | 1 original, 2 reenvío; NOT NULL |
| metodo_pago | VARCHAR(20) | Método de esta versión; NOT NULL |
| ruta_archivo | VARCHAR(500) | Ruta relativa privada; NOT NULL |
| estado | VARCHAR(20) | Estado de esta versión; NOT NULL |
| fecha_envio | DATETIME | NOT NULL |
| revisado_por | BIGINT | FK usuario; NULL hasta primera revisión |
| fecha_revision | DATETIME | NULL hasta primera revisión |
| motivo_rechazo | VARCHAR(500) | Motivo público de primera decisión negativa; NULL inicialmente |

**Restricciones:** `UNIQUE(pago_id, numero_version)`, `CHECK (numero_version IN (1,2))`. Conservar siempre versión 1; no sobrescribir su archivo. El método, fecha de envío y ruta de cada versión son inmutables. El estado del pago y de la versión actual deben coincidir durante Sprint 2. El estado puede cambiar si una resolución excepcional aprueba un rechazo, pero conservar el revisor, fecha y motivo originales. Si todavía no existe revisión, registrar primera decisión al resolver. Una cancelación excepcional de un pendiente registra motivo público fijo, no la justificación interna; si ya estaba rechazado, conserva la primera revisión.

Ejemplo después del reenvío de la reserva 51 (pago 80 EN_REVISION):

| id | pago_id | version | metodo_pago | estado | fecha_envio | ruta_archivo |
|---|---|---|---|---|---|---|
| 101 | 80 | 1 | YAPE | RECHAZADO | 25/12 09:00 | a1.png |
| 102 | 80 | 2 | PLIN | EN_REVISION | 25/12 16:00 | b2.png |

### 3.3. Datos eliminados y fuente de información

| Campo eliminado | Fuente / comportamiento |
|---|---|
| pagos.metodo_pago | Mayor numero_version en comprobantes |
| pagos.fecha_creacion | Fecha de reserva / envío de versión 1 |
| pagos.entidad_receptora | Alias único de cuenta, que ya identifica entidad y cuenta |
| pagos.importe_verificado | Validar importe recibido en DTO; no persistir. Si aprobado, importe igual a precio_total congelado |
| pagos.resuelto_por, fecha_resolucion, motivo_resolucion | Decisión final de DV1 después de RETENCION |
| comprobantes.tipo_mime | Extensión generada por backend tras validar contenido |
| comprobantes.tamano_bytes | Validación al recibir el archivo; Files.size al leer si se necesita |

**No se elimina ninguna validación.** Para importes parciales o excedentes, conservar información necesaria en el motivo público de observación, sin datos sensibles. No se lleva contabilidad estructurada de esos importes; Sprint 3 debe reevaluarla antes de implementar devoluciones.

### 3.4. JPA y migraciones

`Pago` tiene `@OneToOne` con Reserva (FK única); `PagoComprobante` tiene `@ManyToOne` con Pago. Enums como `@Enumerated(EnumType.STRING)`, IDs Long, fechas LocalDateTime (Lima, segundos). BigDecimal para validar importe (no columna en Pago). Sin eliminación en cascada de historial. Consultar comprobante actual por mayor versión, y resúmenes por lote.

Flyway: aplicar las dos tablas DV1 primero. Seguir el orden y los acuerdos del contrato v1.7, sección 5. Si ya existen tablas anteriores, migrar/validar los datos de forma segura antes de quitar columnas; no modificar migraciones aplicadas. En particular conservar información de movimientos y resolución antes de eliminar columnas.

---

## 4. Lógica de pagos y seguridad de archivos

### 4.1. Registro inicial y reenvío

```mermaid
flowchart LR
    A[Pago EN_REVISION] --> B[Versión 1]
    B -->|Observación| C[Pago RECHAZADO]
    C -->|Reenvío autorizado| D[Versión 2]
    D --> E[Pago EN_REVISION]
```

**Registro inicial:** DV1 valida precio, cupos y salida; el coordinador llama a DV2 para validar archivo y método, guardar imagen, crear pago y versión 1. Todo o nada.

**Reenvío:**

1. Bloquear reserva y pago en el orden común. DV1 comprueba propietario, estado, plazo y `reenvioUtilizado=false`.
2. DV2 exige pago y comprobante actual rechazados, versión 1 y archivo válido. Permitir corregir el método.
3. Crear versión 2 con estado `EN_REVISION`, actualizar el estado del pago (el método vive solo en versión 2) y pedir a DV1 volver a `PENDIENTE`.
4. DV1 marca `reenvioUtilizado=true`, limpia plazo y conserva retención previa. No borrar versión 1.

### 4.2. Aprobación y control de abonos reutilizados

ADMIN consulta el importe de la reserva y el comprobante actual. Verifica el movimiento en la cuenta real de la agencia, no solo en la captura. Al aprobar, persiste solo cuenta receptora y referencia; el importe se recibe y valida, pero no se almacena de nuevo.

**Ejemplo:** una reserva cuesta S/ 800. El administrador constata S/ 800 en la cuenta y la referencia `009821`. Puede aprobar si la referencia identifica un movimiento único y la reserva sigue siendo elegible. Si otra reserva presenta la misma cuenta y referencia ya aplicadas, devolver `409` sin aprobar.

El backend compara el importe con `reserva.precioTotal` mediante `BigDecimal.compareTo`. No lo toma del comprobante ni recalcula el precio. Valida número de versión, estados y límite de salida con DV1. El índice único sobre cuenta_receptora y referencia_operacion es obligatorio: consultar antes de guardar no basta ante dos solicitudes simultáneas. Traducir la violación de esa restricción a `409`; revertir ambas entidades.

### 4.3. Observación y retención

```mermaid
flowchart TD
    A[ADMIN observa con motivo] --> B{Segundo rechazo o salida alcanzada?}
    B -->|Sí| D[DV1 activa retención]
    B -->|No| C{Casilla de retención o retención previa?}
    C -->|Sí| D
    C -->|No| E[Corrección ordinaria]
    D --> F[OBSERVADA / RECHAZADO]
    E --> F
```

- DV2 registra rechazo, revisor, fecha y motivo del comprobante actual.
- DV1 fija el plazo original de 24 h en primera observación antes de salida; calcula el límite efectivo. En segundo rechazo o salida alcanzada no abre otro plazo.
- DV2 envía la casilla de ADMIN al coordinador; DV1 activa o conserva retención cuando corresponda y registra `RETENCION` en `reserva_decisiones`.
- Si ADMIN no marca la casilla, debe haber verificado que no hay indicios de abono que exijan retener. El segundo rechazo fuerza retención aunque la casilla sea false.
- DV1 es dueño de `/retener`, vencimientos y disponibilidad. DV2 no crea ni libera cupos directamente.

**Ejemplo de activación de retención:**

| Revisión de ADMIN | Casilla enviada | Retención final (DV1) |
|---|---|---|
| Primera imagen ilegible, sin indicios de abono | false | false |
| Se constata S/ 600 de S/ 800 | true | true |
| Se observa la segunda versión | false | true (automática) |

Son situaciones alternativas; no tres observaciones de la misma reserva. DV2 conserva el motivo de revisión y DV1 registra la retención si es nueva.

### 4.4. Resolución excepcional

| ADMIN verifica | Resultado |
|---|---|
| Abono completo, único y salida aún no alcanzada | CONFIRMADA / APROBADO |
| No se recibió ningún dinero correspondiente a esa reserva (ni parcial ni excedente) | CANCELADA / RECHAZADO |
| Dudas, importe incorrecto o dinero recibido sin posibilidad de servicio | Conservar retención, sin cierre ni devolución |

El coordinador exige reserva abierta con retención efectiva, motivo y versión actual. DV2 valida la decisión financiera y DV1 valida la reserva. Una retención se materializa dentro de la transacción si todavía era solo efectiva por llegada de salida. La aprobación de una retenida se realiza por `/resolver`, no por `/aprobar`.

DV1 registra la confirmación/cancelación con actor, fecha y motivo en reserva_decisiones y limpia plazo y retención. DV2 actualiza el pago y la versión actual y conserva su primera revisión. No modificar revisiones anteriores. El historial financiero de DV2 no incluye la resolución administrativa; DV1 la obtiene de su propio historial de seis campos, sin almacenar los estados históricos de la reserva. Si se cancela una `PENDIENTE` retenida, el pago y su comprobante pasan a `RECHAZADO`; registrar primera revisión con motivo público fijo: «No se verificó ningún abono correspondiente a la reserva».

No reabrir reservas vencidas ni canceladas. Si aparece un abono después del vencimiento, orientar al canal oficial de la agencia. Devoluciones: Sprint 3.

### 4.5. Almacenamiento privado

| Regla | Implementación |
|---|---|
| Formato | JPG/JPEG, PNG y WEBP; verificar extensión, MIME permitido y contenido real válido, no solo cabecera declarada. |
| Tamaño | Máximo 5 MiB (5 × 1024 × 1024 bytes). Rechazar vacío o corrupto. |
| Nombre | Generar nombre aleatorio con extensión canónica .jpg, .png o .webp según contenido validado; nunca usar nombre original como ruta. |
| Ubicación | Carpeta privada configurable, fuera de recursos estáticos. Persistirla en el despliegue. |
| Lectura | Solo mediante endpoint autenticado; nunca devolver la ruta interna. |
| Historial | No sobrescribir ni eliminar archivo previo al reenviar. |

**Ejemplo de configuración (adaptar a la existente):**

```properties
app.pagos.storage-dir=${PAGOS_STORAGE_DIR}
spring.servlet.multipart.max-file-size=5MB
spring.servlet.multipart.max-request-size=6MB
```

El límite de solicitud deja margen para los datos multipart. Revisar configuración global con el responsable técnico; no duplicarla. Validar límites y formato también en Service, impedir traversal y servir solo tipos permitidos según la extensión canónica del servidor (mapeo fijo jpg→image/jpeg, png→image/png, webp→image/webp; no depender de Files.probeContentType). No persistir MIME ni tamaño. Para WEBP usar un validador/lector compatible si el disponible no lo admite.

**Si falla la base de datos:** `@Transactional` no revierte archivos. Registrar la limpieza del archivo nuevo mediante sincronización de la transacción (`afterCompletion` si no hubo commit), además de limpiar escrituras parciales si falla el almacenamiento. No borrar comprobantes históricos. Registrar fallos de limpieza sin datos sensibles para atención técnica; no crear otro scheduler en el MVP.

---
## 5. Contratos API y DTOs

### 5.1. Endpoints de DV2

| Método y ruta | Permiso | Éxito |
|---|---|---|
| GET `/api/reservas/{id}/comprobante` | Propietario o ADMIN | 200, imagen |
| PUT `/api/reservas/{id}/comprobante` | CLIENTE propietario | 200, resumen actualizado |
| PATCH `/api/reservas/{id}/aprobar` | ADMIN | 200, resumen actualizado |
| PATCH `/api/reservas/{id}/observar` | ADMIN | 200, resumen actualizado |
| PATCH `/api/reservas/{id}/resolver` | ADMIN | 200, resumen actualizado |

DV1 expone `POST /api/reservas`, los listados, el detalle y `/retener`. No crear otros mappings para esas operaciones.

**Servicios de entrada de DV2:**

| Controller y operación | Servicio y método |
|---|---|
| ComprobanteController: GET | `ComprobanteConsultaService.obtener(id, actorId, esAdmin, numeroVersion)` |
| ComprobanteController: PUT | `ReservaPagoWorkflowService.reenviar(id, clienteId, metodoPago, comprobante)` |
| PagoRevisionController: aprobar | `ReservaPagoWorkflowService.aprobar(id, adminId, datos)` |
| PagoRevisionController: observar | `ReservaPagoWorkflowService.observar(id, adminId, datos)` |
| PagoRevisionController: resolver | `ReservaPagoWorkflowService.resolver(id, adminId, datos)` |

No ejecutar bloqueos ni transacciones en controllers. Obtener actor y rol del JWT; validar el DTO y delegar. Firmas y retornos: contrato v1.7, secciones 2.3 y 3.

### 5.2. Registrar pago inicial (integración, endpoint DV1)

`POST /api/reservas` — `multipart/form-data`.

Parte `datos` (`application/json`):

```json
{
  "salidaId": 10,
  "cantidadPersonas": 2,
  "precioUnitarioConsultado": 400.00,
  "metodoPago": "YAPE"
}
```

Parte `comprobante`: imagen obligatoria. El request y el controller son de DV1. DV2 recibe `reservaId`, `MetodoPago` y `MultipartFile` mediante el servicio. No crear un `POST /api/pagos` separado. Respuesta: `201 ReservaDetalleResponse` de DV1.

### 5.3. Consultar comprobante

`GET /api/reservas/{id}/comprobante`

Por defecto devuelve la imagen de la versión actual. Para ADMIN, se admite el parámetro opcional `?numeroVersion=1` (o `2`) para obtener una imagen específica. La pantalla de imágenes históricas se posterga al Sprint 3; el backend conserva el acceso por versión para garantizar una revisión consistente. El propietario solo accede a la versión actual. ADMIN debe pedir explícitamente la versión mostrada en el detalle y enviar ese mismo numeroVersion al decidir. Ejemplo: si abre la 1 y luego el cliente reenvía la 2, aprobar la 1 devuelve 409. Verificar autorización y versión en la misma lectura consistente; el contrato v1.7 define el método de imagen.

Respuesta `200` con los bytes de la imagen:

- `Content-Type`: MIME validado (`image/jpeg`, `image/png` o `image/webp`).
- `Content-Disposition: inline` y `Cache-Control: no-store`.
- `X-Content-Type-Options: nosniff`.

La imagen viaja como archivo binario por HTTP, **no se guarda como BLOB en MySQL** ni se devuelve como Base64. El frontend hace una petición autenticada y puede mostrar el Blob recibido. Comprobar permisos antes de abrir el archivo.

**Ejemplo:** `GET /api/reservas/51/comprobante` entrega la imagen actual. Si ya se reenvió, ADMIN puede recuperar la original con `GET /api/reservas/51/comprobante?numeroVersion=1`. El cliente no puede consultar una versión anterior (403). No se devuelve una ruta del disco.

### 5.4. Reenviar comprobante

`PUT /api/reservas/{id}/comprobante` — `multipart/form-data`.

| Parte | Tipo | Ejemplo |
|---|---|---|
| `metodoPago` | Texto (enum) | PLIN |
| `comprobante` | Archivo | comprobante.png |

Precondiciones: cliente propietario, reserva `OBSERVADA`, pago y versión actual `RECHAZADO`, único reenvío sin utilizar y plazo efectivo vigente. Se conserva cualquier retención previa.

Respuesta `200`: `PagoRevisionResponse` (sección 5.8). Si se repite el reenvío, `409`.

**Ejemplo:** el comprobante 1 se observó el 25/12 a las 10:00. El cliente envía `PUT /api/reservas/51/comprobante` el 25/12 a las 16:00 con método PLIN y una imagen nueva. Respuesta 200: `numeroVersion=2`, `estadoReserva=PENDIENTE`, `estadoPago=EN_REVISION`, `reenvioUtilizado=true`. Si vuelve a intentarlo, 409.

### 5.5. Aprobar comprobante

`PATCH /api/reservas/{id}/aprobar` — `application/json`.

```json
{
  "numeroVersion": 1,
  "movimiento": {
    "cuentaReceptora": "BCP_01",
    "referenciaOperacion": "009821",
    "importeVerificado": 800.00
  }
}
```

BCP_01 es ilustrativo; elegir únicamente alias predefinidos de la cuenta real. La referencia debe identificar inequívocamente el movimiento dentro de esa cuenta.

- Solo `PENDIENTE / EN_REVISION`, comprobante actual en revisión y reserva sin retención efectiva.
- Validar versión, importe, unicidad del movimiento y límite de salida antes de confirmar.
- `200`: reserva `CONFIRMADA`, pago `APROBADO`. Si hay retención, utilizar `/resolver`. Si ya se aprobó o la versión cambió, `409`.

**Resultados posibles para el JSON de aprobación anterior:**

| Situación | Resultado |
|---|---|
| S/ 800 verificados, versión 1 vigente, sin retención, a tiempo | 200; CONFIRMADA / APROBADO |
| El importe verificado es S/ 600 | 409; no aprobar |
| La cuenta y referencia ya pertenecen a otro pago aprobado | 409; no aprobar |
| ADMIN abrió la versión 1, pero ahora la versión actual es 2 | 409; volver a consultar |

### 5.6. Observar comprobante

`PATCH /api/reservas/{id}/observar` — `application/json`.

```json
{
  "motivo": "Se recibió un importe inferior al total.",
  "requiereRevisionManual": true,
  "numeroVersion": 1
}
```

- Solo `PENDIENTE / EN_REVISION` y versión actual en revisión.
- Motivo público obligatorio, apto para el cliente, máximo 500 caracteres; casilla de retención por defecto false. No incluir datos de terceros o motivos internos; si se necesita registrar un motivo interno de retención, ADMIN puede usar /retener previamente si aún procede. El servidor fuerza retención en segundo rechazo o al alcanzar la salida, y conserva la previa.
- `200`: `OBSERVADA / RECHAZADO`, con plazo efectivo si procede. Si la salida ya llegó, observar sin abrir plazo y retener.

### 5.7. Resolver caso excepcional

`PATCH /api/reservas/{id}/resolver` — `application/json`.

**Ejemplo: confirmar un pago observado o pendiente con retención.**

```json
{
  "decision": "CONFIRMAR",
  "numeroVersion": 2,
  "motivo": "Se verificó el abono completo en la cuenta receptora.",
  "movimiento": {
    "cuentaReceptora": "BCP_01",
    "referenciaOperacion": "009835",
    "importeVerificado": 800.00
  }
}
```

**Ejemplo: cancelar únicamente si no hubo ningún abono correspondiente a la reserva.**

```json
{
  "decision": "CANCELAR_SIN_ABONO",
  "numeroVersion": 2,
  "motivo": "Se verificaron los movimientos y no se recibió ningún abono correspondiente a la reserva."
}
```

| Decisión | Validación | Resultado |
|---|---|---|
| `CONFIRMAR` | Movimiento obligatorio, importe exacto, único y salida no alcanzada | CONFIRMADA / APROBADO |
| `CANCELAR_SIN_ABONO` | ADMIN verificó que no se recibió dinero alguno correspondiente a la reserva, motivo obligatorio, sin objeto movimiento | CANCELADA / RECHAZADO |

Ambas requieren reserva abierta con retención efectiva y versión actual. Si hay dudas o dinero recibido sin servicio, no enviar ninguna decisión de cierre: mantener retenida. El sistema no se conecta a bancos; la constatación financiera es responsabilidad de ADMIN.

### 5.8. DTOs de entrada y salida

Los records Java exactos de `MovimientoVerificadoRequest`, `AprobarPagoRequest`, `ObservarPagoRequest`, `ResolverPagoRequest`, `PagoRevisionResponse`, `PagoResumenResponse` y `PagoHistorialResponse` están en el contrato v1.7, sección 3. DV2 los implementa una sola vez. El DTO de movimiento conserva importeVerificado para validar y reemplaza entidad/cuenta separadas por un alias de cuenta. No persiste el importe.

Ejemplo 200 tras observar la versión 1 el 25/12 a las 10:00 (ADMIN):

```json
{
  "reservaId": 51,
  "estadoReserva": "OBSERVADA",
  "estadoPago": "RECHAZADO",
  "metodoPago": "YAPE",
  "numeroVersion": 1,
  "fechaVencimientoCorreccion": "2026-12-26T10:00:00",
  "reenvioUtilizado": false,
  "requiereRevisionManual": false,
  "permiteReenvio": false
}
```

Para el propietario, el detalle devolvería permiteReenvio=true mientras esté a tiempo. El plazo se calcula en DV1, no en DV2. Al alcanzar el límite se muestra null. El motivo público de observación se obtiene del detalle. En cancelación excepcional DV1 muestra el motivo público fijo, no el motivo administrativo.

### 5.9. Errores y seguridad

| HTTP | Caso |
|---|---|
| 400 | Datos inválidos, motivo vacío, comprobante faltante, vacío o corrupto |
| 401 / 403 | JWT inválido/ausente, rol o propiedad insuficiente |
| 404 | Reserva, pago, versión o archivo inexistente |
| 409 | Estado o versión incompatible, reenvío agotado, plazo vencido, importe no coincidente o abono reutilizado |
| 413 / 415 | Archivo supera límite / formato no permitido |
| 500 | Error interno sin detalles privados |

Reutilizar Spring Security y `GlobalExceptionHandler`. Verificar autorización en Service además del Controller. No devolver rutas, tokens, datos bancarios, IDs de revisores ni motivos internos al cliente. Los motivos públicos no deben contener información de terceros. No exponer entidades JPA.

---

## 6. Integración y organización del código

### 6.1. Contratos y arquitectura

El contrato v1.7, secciones 3–5, define las firmas completas de `PagoService` (10 métodos) y `ReservaPagoWorkflowService` (5 operaciones públicas). DV2 implementa `PagoServiceImpl` con @Service y @Override. Los consumidores inyectan la interfaz. `ComprobanteStorageService` sigue siendo clase concreta.

| Componente | Objetivo y responsabilidad | Dependencias principales |
|---|---|---|
| `PagoService` / `PagoServiceImpl` | Aplicar las reglas financieras y de versiones: registro, bloqueo, revisión, reenvío, resolución y consultas. | Repositorios de Pago/Comprobante y ComprobanteStorageService; no inyecta ReservaService. |
| `ComprobanteStorageService` | Validar contenido, guardar y recuperar archivos privados y compensar escrituras fallidas. | Sistema de archivos y configuración de almacenamiento; no decide estados. |
| `ComprobanteConsultaService` | Autorizar el acceso y recuperar la versión permitida en una lectura consistente. | ReservaService y PagoService. |
| `ComprobanteController` | Recibir solicitudes HTTP de consulta y reenvío; entregar imagen o respuesta JSON. | ComprobanteConsultaService y ReservaPagoWorkflowService. |
| `PagoRevisionController` | Recibir decisiones de ADMIN y delegar su ejecución integrada. | ReservaPagoWorkflowService. |

**Ejemplo de selección:** consultar una imagen usa ComprobanteConsultaService; aprobar, observar, reenviar o resolver usa el Workflow, que llama a PagoService y ReservaService.

DV2 nunca inyecta ReservaService dentro de PagoServiceImpl. Para consultar imagen, ComprobanteConsultaService abre una lectura consistente según el contrato (sección 3.5). El coordinador llama a los dos dominios para escrituras. No crear otro coordinador.

### 6.2. Ejemplo de lectura del comprobante

```mermaid
flowchart TD
    C[ComprobanteController] --> Q[ComprobanteConsultaService.obtener]
    Q --> R[ReservaService.verificarAcceso]
    Q --> P[PagoService.obtenerComprobante]
    P --> S[ComprobanteStorageService]
    S --> A[Archivo privado]
```

El método público `ComprobanteConsultaService.obtener(reservaId, actorId, esAdmin, numeroVersion)` abre una transacción readOnly REPEATABLE_READ y verifica el acceso mediante ReservaService antes de llamar a `PagoService.obtenerComprobante(reservaId, numeroVersion, esAdmin)`. Devuelve `ComprobanteArchivoResponse(Resource archivo, String tipoMime)`, no una ruta física. Un parámetro null significa versión actual. Si CLIENTE solicita una versión distinta de la actual, 403; si ADMIN solicita versión inexistente, 404. Solo tipos y extensiones generados y validados por backend. El controller construye ResponseEntity con los headers de 5.3.

### 6.3. Ejemplo de coordinación

El coordinador observa el pago y la reserva, en ese orden, bajo una sola transacción. La firma de observar devuelve PagoRevisionResponse; consultar el ejemplo completo en contrato v1.7, sección 4. No duplicar esa lógica en el controller ni en PagoServiceImpl.

### 6.4. Transacciones

Respetar orden de bloqueos y reglas de rollback del contrato v1.7, sección 5. Bloquear el pago y su versión actual; revalidar versión y estados bajo bloqueo. En el reenvío insertar una nueva fila y cambiar estado del pago; no escribir método en Pago. No abrir REQUIRES_NEW. La compensación de archivos se explica en 4.5.

### 6.5. Estructura de carpetas

```text
com.visiontour/                       # adaptar al paquete real
├── reserva/                          # DV1
├── workflow/ReservaPagoWorkflowService.java  # DV1, revisión DV2
└── pago/                             # DV2
    ├── controller/
    │   ├── ComprobanteController.java
    │   └── PagoRevisionController.java
    ├── dto/
    │   ├── request/                  # Aprobar, Observar, Resolver, Movimiento
    │   └── response/                 # Resumen, Historial, Revision
    ├── entity/                       # Pago, PagoComprobante
    ├── enums/                        # MetodoPago, EstadoPago, EstadoComprobante, DecisionResolucion, CuentaReceptora
    ├── repository/                   # PagoRepository, PagoComprobanteRepository
    └── service/
        ├── PagoService.java          # interfaz
        ├── ComprobanteStorageService.java # clase
        ├── ComprobanteConsultaService.java # clase
        └── impl/PagoServiceImpl.java # @Service
```

No duplicar DTOs de Reserva ni crear otro coordinador. Coordinar cambios en seguridad, errores globales y multipart con el responsable técnico.

---

## 7. Entrega de DV2

### 7.1. Orden de implementación

| Orden | Tarea |
|---|---|
| 1 | Ratificar contratos, entidades compartidas y versiones Flyway con DV1. |
| 2 | Publicar interfaz, enums, DTOs, entidades y migraciones acordadas en la base común; crear repositorios e implementación en su rama. |
| 3 | Implementar almacenamiento privado y pruebas de validación. |
| 4 | Implementar pago inicial, lectura y resúmenes. |
| 5 | Implementar observación, reenvío, aprobación y resolución. |
| 6 | Integrar con coordinador, verificar concurrencia y abrir PR. |

Trabajar en `feature/pagos`. Fusionar primero la base contractual y migraciones necesarias; usar mocks de Reserva en pruebas sin esperar a terminar DV1. Nunca usar mocks en producción. DV2 no modifica `reserva/**` ni el coordinador sin acordarlo.

### 7.2. Pruebas mínimas

| Caso | Resultado esperado |
|---|---|
| Crear válido / archivo ausente / fallo SQL o commit | Pago y versión 1 completos / error sin registros incompletos ni archivo nuevo huérfano |
| Archivo vacío, corrupto, extensión/MIME falsos, formato no permitido, superior al límite | 400, 415 o 413 según causa |
| Dueño, otro cliente, ADMIN y versión histórica | Lectura autorizada; 403 para ajenos o historial no permitido; sin rutas privadas |
| Aprobar con movimiento válido / importe incorrecto / cuenta y referencia repetidas | Confirmación / 409 / 409 |
| Dos aprobaciones simultáneas del mismo movimiento | Solo una aprobación, incluso en distintas salidas |
| Observar primera vez / motivo vacío / versión incorrecta | Rechazo con plazo / 400 / 409 |
| Casilla true, segundo rechazo, llegada de salida, retención previa | Retención según DV1; no liberar cupos indebidamente |
| Reenviar una vez / segundo intento / límite alcanzado | Versión 2 conservando original / 409 / 409 |
| Reenvío con retención | Conserva retención, cambia a EN_REVISION y registra fecha de envío de la nueva versión |
| Resolver: abono completo antes de salida / ausencia de abono | CONFIRMADA/APROBADO o CANCELADA/RECHAZADO con trazabilidad |
| Resolver comprobante rechazado anteriormente | Conserva revisor, motivo y fecha inicial; registra resolución posterior |
| Intentar confirmar tras salida, editar aprobado, reabrir final o devolver | Operación rechazada o no disponible |
| Revisión o reenvío concurrente con scheduler | Estados compatibles, sin doble versión ni liberación indebida |
| Resúmenes e historial ADMIN | Fecha de envío corresponde a la versión actual; historial de revisión conservado y cliente sin datos sensibles |

Simular las interfaces con Mockito en pruebas unitarias; no usar mocks productivos. Una interfaz no registra un bean Spring; iniciar el contexto completo cuando estén disponibles las implementaciones reales. JUnit/Mockito para reglas; `Clock` fijo para plazos; MySQL real para verificar índices únicos, rollback y bloqueos. Ejecutar pruebas conjuntas con DV1.

### 7.3. Definition of Done

- [ ] Dos tablas (5 y 10 campos) y cinco endpoints DV2 implementados.
- [ ] Registro inicial integrado con `POST /api/reservas`.
- [ ] Archivos privados, hasta dos versiones y trazabilidad mínima.
- [ ] Verificación manual del abono y control de reutilización.
- [ ] Estados sincronizados, retención coordinada y pruebas aprobadas.
- [ ] Sin devoluciones, edición libre ni lógica duplicada de DV1.
- [ ] PR revisado y migraciones aplicadas.

**Antes de integrar:** seguir checklist del contrato v1.7. Confirmar alias reales de cuenta, unicidad de referencia, almacenamiento persistente, formato global de errores y números Flyway con el equipo. Confirmar con la agencia su canal oficial. El repositorio y las migraciones reales no se han inspeccionado; esta especificación no certifica compilación ni pruebas ejecutadas.
