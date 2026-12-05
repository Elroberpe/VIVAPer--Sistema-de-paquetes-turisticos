# VIVAAIR | Contrato técnico de integración — Reservas y Pagos

**Sprint 2 · MVP · Versión 1.7 · Destinatarios: DV1 y DV2**  
**Estado:** contratos documentados para ratificación conjunta y adaptación al repositorio real.  
**Referencias:** documento funcional v1.9, Backend Reservas v2.3 y Backend Pagos v2.3.

**Cambio v1.7:** retirar el indicador de urgencia de los DTOs y reglas del Sprint 2; postergar la pantalla de imágenes históricas al Sprint 3. Se mantienen las tablas, endpoints, firmas de servicios, historial de revisión y lectura por versión.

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

**Lectura rápida:** primero revisar las secciones 1 y 3 para saber quién implementa qué. Usar la sección 4 para entender las llamadas y la sección 7 para preparar las ramas. El resto se consulta al implementar.

## 1. Objetivo y responsabilidades

Este documento define cómo se comunican los dos módulos dentro de la misma aplicación Spring Boot y base MySQL. No sustituye las especificaciones individuales: fija los acuerdos compartidos que ambos deben respetar.

### 1.1. Definición y objetivo de los módulos

| Módulo | Definición | Objetivo |
|---|---|---|
| Reservas — DV1 | Administra solicitudes de reserva de salidas turísticas y su ciclo de vida. | Garantizar precios, cupos, plazos y estados correctos, sin sobreventa. |
| Pagos — DV2 | Administra el pago de cada reserva y sus comprobantes; el dinero se abona fuera del sistema. | Facilitar la verificación administrativa del abono, conservar comprobantes y evitar la reutilización de movimientos. |

**Objetivo de integración:** mantener consistentes los dos dominios durante las cinco escrituras compartidas, sin duplicar sus reglas ni crear dependencias circulares.

### 1.2. Objetivo y dependencias de los servicios

| Componente | Objetivo / límite de responsabilidad | Dependencias principales | Dueño |
|---|---|---|---|
| `ReservaService` / `ReservaServiceImpl` | Reglas de reserva, cupos, estados, plazos, retención, acceso y decisiones; no escribe Pagos. | Repositorios de Reserva y datos de Usuarios/Paquetes/Salidas. | DV1 |
| `ReservaConsultaService` | Componer listados, detalle e indicadores; no modifica estados. | ReservaService, PagoService y consultas de Reserva. | DV1 |
| `ReservaRetencionService` | Bloquear, retener y construir el detalle en una transacción; no escribe Pagos. | ReservaService, ReservaConsultaService, Clock. | DV1 |
| `PagoService` / `PagoServiceImpl` | Reglas financieras, revisión, versiones y consultas; no modifica cupos ni plazos. | Repositorios de Pago/Comprobante, ComprobanteStorageService. | DV2 |
| `ComprobanteStorageService` | Validar, almacenar y recuperar imágenes privadas; compensar escrituras fallidas. No decide estados. | Sistema de archivos y configuración. | DV2 |
| `ComprobanteConsultaService` | Verificar autorización y recuperar la versión permitida. | ReservaService, PagoService. | DV2 |
| `ReservaPagoWorkflowService` | Coordinar las cinco escrituras integradas en una transacción SQL; no duplicar lógica de los dominios. | ReservaService, PagoService, ReservaConsultaService, Clock. | DV1 (revisión DV2) |
| `ReservaVencimientoScheduler` | Seleccionar candidatos y disparar el procesamiento de límites por reserva. | Consulta de candidatos, ReservaService. | DV1 |

**Ejemplo:** para reservar 2 cupos por S/ 800, el Workflow solicita a ReservaService validar y registrar la reserva, y a PagoService registrar el pago y el comprobante. PagoService utiliza ComprobanteStorageService para la imagen. Si falla una escritura, se revierte la transacción SQL y se aplica la compensación de archivo nuevo. Para consultar después la reserva, se usa ReservaConsultaService, no el Workflow.

### 1.3. Propiedad del código y arquitectura

| Propietario | Responsabilidad |
|---|---|
| DV1 — `reserva/**` | Precio, cupos, estados de reserva, plazo, reenvío utilizado, retención e historial de decisiones. |
| DV2 — `pago/**` | Pago, estados financieros, comprobantes, almacenamiento, verificación de importe y unicidad del abono. |
| DV1 — `workflow/ReservaPagoWorkflowService.java` | Coordinar las escrituras de ambos módulos; DV2 revisa los cambios. |
| Ambos | Contratos Java, integración, pruebas y cambios compartidos acordados. |

```mermaid
flowchart TD
    RC[ReservaController - DV1] --> W[ReservaPagoWorkflowService - DV1]
    PC[Controllers de Pago - DV2] --> W
    W --> R[ReservaService - interfaz]
    W --> P[PagoService - interfaz]
    RI[ReservaServiceImpl - DV1] -. implementa .-> R
    PI[PagoServiceImpl - DV2] -. implementa .-> P
    RI --> RR[ReservaRepository]
    PI --> PR[Repositorios Pago y Comprobante]
    PI --> F[ComprobanteStorageService]
    RC --> T[ReservaRetencionService - DV1]
    T --> R
    T --> Q
    RC --> Q[ReservaConsultaService]
    Q --> R
    Q --> P
    PC --> L[ComprobanteConsultaService - DV2]
    L --> R
    L --> P
    S[Scheduler - DV1] --> R
```

- Los servicios de dominio no se inyectan entre sí. El coordinador llama a ambos; no hay llamadas HTTP internas.
- Las consultas no pasan por el coordinador de escritura. El scheduler solo modifica Reservas. Las lecturas compuestas de detalle/listado usan una transacción readOnly con REPEATABLE_READ en MySQL (sin bloqueos de escritura), verificando autorización en la misma lectura. No aplicar esa lectura aislada dentro del coordinador: al construir respuesta de escritura usar la transacción existente y sus datos gestionados.
- No agregar otro coordinador, microservicios, tablas ni endpoints de devoluciones. `DEVUELTO` queda reservado para Sprint 3.
- Fuera de Sprint 2: indicador de urgencia y pantalla de imágenes históricas. Mantener el historial administrativo, los archivos de ambas versiones y la lectura por versión; no retirar métodos ni permisos existentes.

## 2. Contratos HTTP compartidos

### 2.1. Propiedad de endpoints

Todas las rutas requieren JWT. Cada ruta y método tiene un único propietario.

| Método | Ruta | Responsable | Permiso | Éxito |
|---|---|---|---|---|
| POST | `/api/reservas` | DV1 | CLIENTE | 201, detalle |
| GET | `/api/reservas/mis-reservas` | DV1 | CLIENTE | 200, página |
| GET | `/api/reservas` | DV1 | ADMIN | 200, página |
| GET | `/api/reservas/{id}` | DV1 | Dueño o ADMIN | 200, detalle |
| PATCH | `/api/reservas/{id}/retener` | DV1 | ADMIN | 200, detalle ADMIN |
| GET | `/api/reservas/{id}/comprobante` | DV2 | Dueño o ADMIN | 200, imagen |
| PUT | `/api/reservas/{id}/comprobante` | DV2 | CLIENTE dueño | 200, revisión |
| PATCH | `/api/reservas/{id}/aprobar` | DV2 | ADMIN | 200, revisión |
| PATCH | `/api/reservas/{id}/observar` | DV2 | ADMIN | 200, revisión |
| PATCH | `/api/reservas/{id}/resolver` | DV2 | ADMIN | 200, revisión |

### 2.2. Solicitudes que ambos deben conocer

**Crear reserva:** `multipart/form-data`, parte `datos` de tipo `application/json` y parte `comprobante` (archivo obligatorio).

```json
{"salidaId":10,"cantidadPersonas":2,"precioUnitarioConsultado":400.00,"metodoPago":"YAPE"}
```

**Reenviar:** `multipart/form-data`, partes `metodoPago` (texto) y `comprobante` (archivo). No se crea otro pago.

**Observar:** `application/json`.

```json
{"motivo":"Posible abono recibido","requiereRevisionManual":true,"numeroVersion":1}
```

**Aprobar:** `application/json`.

```json
{
  "numeroVersion":1,
  "movimiento":{
    "cuentaReceptora":"BCP_01",
    "referenciaOperacion":"009821",
    "importeVerificado":800.00
  }
}
```

**Retener posteriormente:** `application/json`, `{"motivo":"Posible abono recibido"}`. No cambia el pago ni reinicia el plazo.

**Resolver:** `application/json`, campos `decision`, `numeroVersion`, `motivo` y `movimiento` (misma estructura de aprobación, obligatorio solo al confirmar).

```json
{"decision":"CANCELAR_SIN_ABONO","numeroVersion":2,"motivo":"Se verificó que no se recibió dinero correspondiente a la reserva."}
```

Valores de `decision`: `CONFIRMAR` y `CANCELAR_SIN_ABONO`. No hay devolución ni desmarcado independiente de retención.

**Validaciones comunes**

| Dato | Regla |
|---|---|
| Motivo | No vacío, máximo 500 caracteres cuando es obligatorio. Observación: público; resolución y /retener: internos. |
| Versión | 1 o 2, obligatoria al aprobar, observar y resolver. |
| Actor | Se obtiene del JWT. |
| Casilla de retención | false por defecto. |
| Movimiento | Cuenta receptora predefinida (alias máximo 30 caracteres) y referencia no vacía (máximo 100). Importe positivo, hasta 10 dígitos enteros y 2 decimales. |
| Precio consultado | No es la fuente de verdad. |

**Lectura:** `GET /comprobante` devuelve la versión actual; ADMIN puede usar `?numeroVersion=1` o `2`. Cliente solo la actual; si solicita otra versión, 403. La pantalla de imágenes históricas se posterga; ADMIN sigue solicitando explícitamente la versión indicada en el detalle para revisar la imagen correcta. Imagen JPG/PNG/WEBP, máximo 5 MiB (5 × 1024 × 1024 bytes); respuesta binaria con MIME validado, `Content-Disposition: inline`, `Cache-Control: no-store`, `X-Content-Type-Options: nosniff`. No BLOB, Base64 ni rutas privadas en JSON.

### 2.3. Mapeo de endpoints, controladores y servicios

El controlador recibe HTTP, valida el DTO, obtiene el actor y rol autenticados y llama a **un método de entrada**. El servicio gestiona permisos de negocio y la transacción. El controlador no ejecuta bloqueos, modifica entidades ni consulta repositorios.

#### ReservaController — DV1

| Endpoint | Servicio de entrada | Método (argumentos en orden) | Respuesta |
|---|---|---|---|
| POST `/api/reservas` | ReservaPagoWorkflowService | `crear(clienteId, datos, comprobante)` | 201 ReservaDetalleResponse |
| GET `/api/reservas` | ReservaConsultaService | `listarAdministracion(adminId, estado, page, size)` | 200 ReservasPaginaResponse |
| GET `/api/reservas/mis-reservas` | ReservaConsultaService | `listarPropias(clienteId, page, size)` | 200 ReservasPaginaResponse |
| GET `/api/reservas/{id}` | ReservaConsultaService | `obtenerDetalle(id, actorId, esAdmin)` | 200 ReservaDetalleResponse |
| PATCH `/api/reservas/{id}/retener` | ReservaRetencionService | `retener(id, adminId, datos)` | 200 ReservaDetalleResponse |

#### Controladores de Pagos — DV2

| Controlador y endpoint (base `/api/reservas`) | Servicio de entrada | Método (argumentos en orden) | Respuesta |
|---|---|---|---|
| ComprobanteController: GET `/{id}/comprobante` | ComprobanteConsultaService | `obtener(id, actorId, esAdmin, numeroVersion)` | 200 imagen binaria |
| ComprobanteController: PUT `/{id}/comprobante` | ReservaPagoWorkflowService | `reenviar(id, clienteId, metodoPago, comprobante)` | 200 PagoRevisionResponse |
| PagoRevisionController: PATCH `/{id}/aprobar` | ReservaPagoWorkflowService | `aprobar(id, adminId, datos)` | 200 PagoRevisionResponse |
| PagoRevisionController: PATCH `/{id}/observar` | ReservaPagoWorkflowService | `observar(id, adminId, datos)` | 200 PagoRevisionResponse |
| PagoRevisionController: PATCH `/{id}/resolver` | ReservaPagoWorkflowService | `resolver(id, adminId, datos)` | 200 PagoRevisionResponse |

`datos` es el request correspondiente al endpoint (sección 3.3). `actorId`, `clienteId`, `adminId` y `esAdmin` se derivan del contexto autenticado, nunca del body o query. El método de entrada valida que coincidan con el contexto. Los servicios de consulta y retención son clases concretas, no interfaces nuevas. Las cinco escrituras integradas siguen en el único Workflow.

| Entrada | Transacción |
|---|---|
| Workflow: crear, aprobar, observar, reenviar, resolver | READ_COMMITTED, escritura |
| ReservaRetencionService.retener | READ_COMMITTED, escritura |
| ReservaService.procesarLimites (scheduler) | READ_COMMITTED, escritura por reserva |
| ReservaConsultaService: listados/detalle | REPEATABLE_READ, readOnly |
| ComprobanteConsultaService.obtener | REPEATABLE_READ, readOnly |

Los métodos de dominio participan en la transacción del caso de uso. No abrir transacciones independientes. `construirDetalle` usa la transacción existente. Ver 3.5 para las dos entradas concretas.

## 3. Contratos Java entre módulos

Las siguientes interfaces son los contratos Java obligatorios entre los módulos (no son endpoints). Cada desarrollador implementa su propia interfaz. Usar los paquetes reales del repositorio; cada DTO/enum se define una sola vez en su módulo propietario.

| Componente | Tipo | Dueño |
|---|---|---|
| `ReservaService` | Interface | DV1 |
| `ReservaServiceImpl` | Clase `@Service` | DV1 |
| `PagoService` | Interface | DV2 |
| `PagoServiceImpl` | Clase `@Service` | DV2 |
| `ReservaConsultaService` | Clase `@Service` | DV1 |
| `ReservaRetencionService` | Clase `@Service` | DV1 |
| `ComprobanteConsultaService` | Clase `@Service` | DV2 |
| `ComprobanteStorageService` | Clase `@Service` | DV2 |
| `ReservaPagoWorkflowService` | Clase `@Service` | DV1 |

Los repositorios siguen siendo interfaces Spring Data JPA. No añadir interfaces para los otros servicios. Anotar las implementaciones con `@Service`, usar inyección por constructor y `@Override`. Los consumidores inyectan `ReservaService` o `PagoService`, no las clases `Impl`. No se permite dependencia circular entre implementaciones.

```text
com.visiontour/                      # adaptar al paquete real
├── reserva/service/
│   ├── ReservaService.java
│   ├── ReservaConsultaService.java
│   ├── ReservaRetencionService.java
│   └── impl/ReservaServiceImpl.java
├── pago/service/
│   ├── PagoService.java
│   ├── ComprobanteStorageService.java
│   ├── ComprobanteConsultaService.java
│   └── impl/PagoServiceImpl.java
└── workflow/ReservaPagoWorkflowService.java
```

Los ejemplos de interfaces omiten `package` e imports; usar los tipos y DTOs ya definidos por sus propietarios.

### 3.1. Métodos que entrega DV1 — ReservaService

```java
public interface ReservaService {
    // Creación y bloqueo
    void bloquearSalidaParaCreacion(Long salidaId);
    Reserva bloquearParaOperacion(Long reservaId);
    Reserva crearPendiente(Long clienteId, Long salidaId, int personas,
                            BigDecimal precioConsultado, LocalDateTime ahora);

    // Cambios de estado
    void confirmarReserva(Reserva r, Long adminId, boolean excepcional,
                           String motivo, LocalDateTime ahora);
    void observarReserva(Reserva r, Long adminId, boolean retener,
                          String motivo, LocalDateTime ahora);
    void validarReenvio(Reserva r, Long clienteId, LocalDateTime ahora);
    void registrarReenvio(Reserva r);
    void retenerReserva(Reserva r, Long actorId, String motivo, LocalDateTime ahora);
    void cancelarSinAbono(Reserva r, Long adminId, String motivo, LocalDateTime ahora);

    // Scheduler y consultas
    void procesarLimites(Long reservaId);
    void verificarAcceso(Long reservaId, Long actorId, boolean esAdmin);
}
```

**ReservaConsultaService (DV1)** expone el cálculo de indicadores para consultas y respuestas del coordinador. Recibe el resumen de DV2 como argumento; `permiteReenvio` es relativo al CLIENTE propietario; esAdmin proviene del contexto autenticado, nunca del body.

```java
IndicadoresReserva calcularIndicadores(Reserva r, PagoResumenResponse pago,
                                        Long actorId, boolean esAdmin, LocalDateTime ahora);
```

```java
// DTO de DV1 (cálculo, no persistencia)
public record IndicadoresReserva(
    LocalDateTime fechaVencimientoCorreccion,
    boolean reenvioUtilizado,
    boolean requiereRevisionManual,
    boolean permiteReenvio
) {}
```

`ReservaServiceImpl` implementa todos los métodos de `ReservaService`.

DV1 valida las condiciones de Reserva antes de cada mutación, registra únicamente RETENCION, CONFIRMACION, CANCELACION y VENCIMIENTO, y nunca escribe tablas de Pago. `bloquearParaOperacion` localiza y bloquea salida y reserva, relee los datos y devuelve la entidad gestionada. `bloquearSalidaParaCreacion` adquiere el bloqueo de salida (y paquete primero, si se acuerda). `crearPendiente` revalida bajo ese bloqueo, persiste y devuelve la entidad Reserva gestionada con su ID generado; no llama a Pago.

### 3.2. Métodos que entrega DV2 — PagoService

```java
public interface PagoService {
    void registrarPagoInicial(Long reservaId, MetodoPago metodo,
                               MultipartFile archivo, LocalDateTime ahora);
    Pago bloquearPago(Long reservaId);

    void aprobarPago(Pago p, int numeroVersion, BigDecimal precioTotal,
                     MovimientoVerificadoRequest movimiento, Long adminId,
                     LocalDateTime ahora);
    void observarPago(Pago p, int numeroVersion, String motivo,
                      Long adminId, LocalDateTime ahora);
    void reemplazarComprobante(Pago p, MetodoPago metodo,
                               MultipartFile archivo, LocalDateTime ahora);
    void resolverPago(Pago p, ResolverPagoRequest datos, BigDecimal precioTotal,
                      Long adminId, LocalDateTime ahora);

    PagoResumenResponse obtenerResumen(Long reservaId);
    Map<Long, PagoResumenResponse> obtenerResumenes(Collection<Long> reservaIds);
    PagoHistorialResponse obtenerHistorial(Long reservaId);
    ComprobanteArchivoResponse obtenerComprobante(Long reservaId,
                                                   Integer numeroVersion, boolean esAdmin);
}
```

`PagoServiceImpl` implementa todos los métodos de `PagoService`. DV2 valida estado del pago y comprobante, versión, método, archivo y movimiento. Bloquea el pago y comprobante actual, en ese orden. No modifica Reserva ni sus cupos. Las consultas de historial son solo para una operación ya autorizada como ADMIN.

### 3.3. DTOs compartidos — definición única

Los bloques siguientes son contratos (cada tipo public en su propio archivo). Imports de Java, Spring y Bean Validation según el repositorio. DV1 es dueño de los DTOs Reserva; DV2 de los DTOs Pago. No copiarlos a otro módulo. En JSON, enums como cadenas y fechas ISO locales Lima. Los IDs son Long y dinero BigDecimal. Las listas vacías se devuelven como [] y los objetos opcionales como null.

#### Solicitudes DV1

```java
public record CrearReservaRequest(
    @NotNull @Positive Long salidaId,
    @NotNull @Positive Integer cantidadPersonas,
    @NotNull @Positive @Digits(integer = 8, fraction = 2)
    BigDecimal precioUnitarioConsultado,
    @NotNull MetodoPago metodoPago
) {}

public record RetenerReservaRequest(
    @NotBlank @Size(max = 500) String motivo
) {}
```

#### Solicitudes DV2

`CuentaReceptora` es un enum de alias predefinidos; BCP_01 e INTERBANK_01 son ejemplos, no cuentas confirmadas. Los valores reales, su correspondencia a una sola cuenta física y la unicidad de referencia deben ratificarse con la agencia antes de aprobar pagos. Ejemplo de declaración (sustituir por valores reales antes de activar aprobaciones): `public enum CuentaReceptora { BCP_01, INTERBANK_01 }`. No aceptar texto libre ni inventar alias distintos para el mismo destino (Yape/Plin/transferencia). `MetodoPago` no identifica por sí mismo la cuenta receptora. Conservar ceros iniciales en referencia; normalizar espacios y reglas de mayúsculas según el identificador real; índice y collation deben respetar esa identidad.

```java
public record MovimientoVerificadoRequest(
    @NotNull CuentaReceptora cuentaReceptora,
    @NotBlank @Size(max = 100) String referenciaOperacion,
    @NotNull @Positive @Digits(integer = 10, fraction = 2)
    BigDecimal importeVerificado
) {}
public record AprobarPagoRequest(
    @NotNull @Min(1) @Max(2) Integer numeroVersion,
    @NotNull @Valid MovimientoVerificadoRequest movimiento
) {}
public record ObservarPagoRequest(
    @NotBlank @Size(max = 500) String motivo,
    boolean requiereRevisionManual,
    @NotNull @Min(1) @Max(2) Integer numeroVersion
) {}
public enum DecisionResolucion { CONFIRMAR, CANCELAR_SIN_ABONO }
public record ResolverPagoRequest(
    @NotNull DecisionResolucion decision,
    @NotNull @Min(1) @Max(2) Integer numeroVersion,
    @NotBlank @Size(max = 500) String motivo,
    @Valid MovimientoVerificadoRequest movimiento
) {}
```

`movimiento` obligatorio al CONFIRMAR, ausente al CANCELAR_SIN_ABONO. Validar importe exacto con BigDecimal.compareTo; persistir solo cuenta y referencia. El importe aprobado se conoce por `reservas.precio_total`, no se guarda nuevamente. El motivo de observación es público; el de resolución es interno. No aceptar actorId del cliente.

#### Respuestas DV2

```java
public record PagoResumenResponse(
    Long id, MetodoPago metodoPago, EstadoPago estadoPago,
    LocalDateTime fechaEnvio, int numeroVersion, String motivoObservacion
) {}
public record ComprobanteArchivoResponse(Resource archivo, String tipoMime) {}
public record ComprobanteHistorialResponse(
    int numeroVersion, MetodoPago metodoPago, EstadoComprobante estado,
    LocalDateTime fechaEnvio, Long revisadoPor, LocalDateTime fechaRevision,
    String motivoRechazo
) {}
public record MovimientoRegistradoResponse(
    CuentaReceptora cuentaReceptora, String referenciaOperacion
) {}
public record PagoHistorialResponse(
    List<ComprobanteHistorialResponse> versiones,
    MovimientoRegistradoResponse movimiento
) {}
public record PagoRevisionResponse(
    Long reservaId, EstadoReserva estadoReserva, EstadoPago estadoPago,
    MetodoPago metodoPago, int numeroVersion,
    LocalDateTime fechaVencimientoCorreccion,
    boolean reenvioUtilizado, boolean requiereRevisionManual,
    boolean permiteReenvio
) {}
```

| Dato | Fuente |
|---|---|
| metodoPago, fechaEnvio, numeroVersion | Comprobante de mayor versión |
| estadoPago | pagos.estado |
| motivoObservacion | Motivo público del comprobante actual si RECHAZADO; null si APROBADO o EN_REVISION |
| versiones | Historial de comprobantes en orden de número ascendente, sin rutas |
| movimiento | Cuenta y referencia si APROBADO; null si no aprobado |
| importe aprobado | Precio total de la reserva, no dato adicional de Pago |
| resolución excepcional | Historial de decisiones de DV1, no PagoHistorialResponse |

`obtenerResumenes`: mapa indexado por reservaId; consultar por lote. Si falta el pago o comprobante de una reserva existente, error de inconsistencia interna, no inventar estados. `obtenerHistorial` se usa solo tras autorizar ADMIN. Primera revisión inmutable incluso si se cambia estado por resolución posterior. `Resource` se usa solo internamente para respuesta HTTP binaria, no JSON.

#### Respuestas DV1

```java
public record ReservaResumenResponse(
    Long id, String paqueteNombre, LocalDate fechaSalida, int cantidadPersonas,
    BigDecimal precioTotal, EstadoReserva estadoReserva, EstadoPago estadoPago,
    LocalDateTime fechaReserva, boolean requiereRevisionManual
) {}
public enum ResultadoCierre { SIN_ABONO, CORRECCION_VENCIDA }
public record ReservaDecisionResponse(
    AccionReserva accion, Long actorId, String motivo, LocalDateTime fecha
) {}
public record DetalleAdministrativoResponse(
    String motivoRetencion, List<ReservaDecisionResponse> decisiones,
    PagoHistorialResponse historialPago
) {}
public record ReservaDetalleResponse(
    Long id, String paqueteNombre, LocalDate fechaSalida, int cantidadPersonas,
    BigDecimal precioTotal, EstadoReserva estadoReserva, EstadoPago estadoPago,
    LocalDateTime fechaReserva, boolean requiereRevisionManual,
    Long salidaId, BigDecimal precioUnitario, MetodoPago metodoPago,
    int numeroVersion, LocalDateTime fechaVencimientoCorreccion,
    boolean reenvioUtilizado, String motivoObservacion, boolean permiteReenvio,
    ResultadoCierre resultadoCierre, DetalleAdministrativoResponse detalleAdministrativo
) {}
public record ReservasPaginaResponse(
    List<ReservaResumenResponse> content, int page, int size,
    long totalElements, int totalPages
) {}
```

`ResultadoCierre` es solo un enum de respuesta, no una columna ni nuevo estado. En CANCELADA: SIN_ABONO, en VENCIDA: CORRECCION_VENCIDA; otros null. Para CANCELADA, DV1 sobrescribe motivo público con «No se verificó ningún abono correspondiente a la reserva», no con motivo interno. Para CLIENTE detalleAdministrativo es null y no se consulta historial ADMIN. Para ADMIN, ordenar decisiones por fecha ASC, id ASC. El historial no conserva estados anteriores ni posteriores a cada decisión. Incluir motivoRetencion solo si retención efectiva (derivar motivo de sistema si no se materializó). Si hay RETENCION seguida de CONFIRMACION/CANCELACION, esa última decisión es la resolución excepcional: actorId, fecha, motivo. No duplicar estos campos ni agregar un DTO adicional de resolución. Mantener datos de primera revisión en historialPago. El frontend puede mostrar el importe aprobado usando precioTotal si estadoPago=APROBADO. No serializar entidades.

**Indicadores:** el plazo expuesto es el efectivo mientras esté vigente; null si no hay plazo o se alcanzó el límite. `permiteReenvio` es false para ADMIN. El estado persistido puede seguir OBSERVADA antes de scheduler; la disponibilidad y los indicadores aplican la expiración inmediatamente. Los cuatro endpoints de mutación de Pago devuelven PagoRevisionResponse construido por el coordinador.

**Métodos de consulta de DV1 (clase concreta ReservaConsultaService):**

```java
ReservaDetalleResponse obtenerDetalle(Long reservaId, Long actorId, boolean esAdmin);
ReservasPaginaResponse listarPropias(Long clienteId, int page, int size);
ReservasPaginaResponse listarAdministracion(Long adminId, EstadoReserva estado, int page, int size);
ReservaDetalleResponse construirDetalle(Reserva r, Long actorId, boolean esAdmin, LocalDateTime ahora);
```

Los tres primeros métodos abren lectura consistente y validan rol/propiedad. El último compone el detalle para el coordinador y para retener dentro de la transacción ya abierta (no iniciar otra ni cambiar aislamiento). También puede usarse internamente en obtenerDetalle con el mismo snapshot. El coordinador usa construirDetalle al crear la reserva.

**Listados:** page=0, size=10 por defecto (1–100), filtro estado opcional ADMIN; orden fecha_reserva DESC, id DESC. Páginas vacías: 200. Los records se definen una vez y las respuestas JSON de los documentos individuales son ejemplos de estos contratos.

### 3.4. Coordinador: firmas públicas e inyección

```java
@Service
@RequiredArgsConstructor
public class ReservaPagoWorkflowService {
    private final ReservaService reservaService;
    private final PagoService pagoService;
    private final ReservaConsultaService reservaConsultaService;
    private final Clock clock;
    // Métodos @Transactional de los casos de uso (sección 4).
}
```

**Firmas de los cinco métodos públicos** de la clase concreta `ReservaPagoWorkflowService` (lista de firmas, no otra interface ni código ejecutable aislado). DV1 los implementa; DV2 consume exactamente estas firmas desde sus controllers. Todos transaccionales con READ_COMMITTED.

```java
ReservaDetalleResponse crear(Long clienteId, CrearReservaRequest datos,
                             MultipartFile comprobante);
PagoRevisionResponse aprobar(Long reservaId, Long adminId, AprobarPagoRequest datos);
PagoRevisionResponse observar(Long reservaId, Long adminId, ObservarPagoRequest datos);
PagoRevisionResponse reenviar(Long reservaId, Long clienteId, MetodoPago metodo,
                              MultipartFile comprobante);
PagoRevisionResponse resolver(Long reservaId, Long adminId, ResolverPagoRequest datos);
```

`/retener` y scheduler son operaciones DV1 sin escritura de Pago. `/retener` usa ReservaRetencionService (sección 3.5); el scheduler invoca procesarLimites. No pasan por el coordinador. Validar roles y actor contra SecurityContext en entradas de escritura, y verificar propiedad donde corresponda; no aceptar actor desde JSON.

Spring inyecta las implementaciones reales de las interfaces. El ejemplo solo muestra el cableado; no es una clase completa. Se asume Lombok si ya está disponible; en caso contrario, usar constructor explícito.

### 3.5. Entradas de retención y lectura de imagen

Se fijan dos clases concretas pequeñas para evitar que el controller maneje transacciones o que ReservaServiceImpl dependa de ReservaConsultaService (que ya consulta ReservaService). No son nuevos coordinadores de escritura entre módulos y no añaden interfaces ni endpoints.

#### ReservaRetencionService — DV1

Firma pública:

```java
ReservaDetalleResponse retener(Long reservaId, Long adminId,
                                RetenerReservaRequest datos);
```

Inyecta `ReservaService`, `ReservaConsultaService` y `Clock`. Método público `@Transactional(isolation = Isolation.READ_COMMITTED)`. Secuencia obligatoria:

1. Validar rol ADMIN, actor autenticado y motivo no vacío (máximo 500).
2. `Reserva r = reservaService.bloquearParaOperacion(reservaId);` (salida → reserva).
3. Capturar `ahora` desde Clock Lima, truncado a segundos.
4. `reservaService.retenerReserva(r, adminId, datos.motivo(), ahora);` valida que esté abierta, ocupe cupos y no esté efectivamente retenida. Devuelve 409 mediante excepción si no cumple. Registrar una decisión RETENCION solo si se activa; conservar estado, plazo y reenvío. No escribe Pago.
5. `return reservaConsultaService.construirDetalle(r, adminId, true, ahora);` dentro de la misma transacción. Las escrituras de Pago adquieren primero el mismo bloqueo de reserva, por lo que el detalle es consistente con el cambio. Si falla la construcción o el commit, revertir también la retención y su decisión.

Ejemplo: ADMIN llama PATCH `/api/reservas/51/retener` con `{"motivo":"Posible abono recibido"}`. La reserva sigue PENDIENTE u OBSERVADA, `requiereRevisionManual=true`, el pago no cambia y los cupos se conservan. Una segunda solicitud devuelve 409 sin duplicar historial. Si el límite de salida ya hizo efectiva la retención, `/retener` devuelve 409; scheduler o resolución exitosa la materializan.

#### ComprobanteConsultaService — DV2

Firma pública:

```java
ComprobanteArchivoResponse obtener(Long reservaId, Long actorId,
                                   boolean esAdmin, Integer numeroVersion);
```

Inyecta `ReservaService` y `PagoService`. Método público `@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)`.

1. Validar JWT, actor y rol CLIENTE/ADMIN; validar versión opcional (1 o 2; otro valor, 400).
2. `reservaService.verificarAcceso(reservaId, actorId, esAdmin);`
3. `return pagoService.obtenerComprobante(reservaId, numeroVersion, esAdmin);`

El método de Pago valida la versión en la misma lectura: null significa actual, propietario no puede leer otra versión (403); ADMIN puede leer versiones existentes (404 si falta). `ComprobanteController` solo convierte el Resource y MIME en ResponseEntity con los encabezados de 2.2. No devuelve rutas ni serializa el Resource como JSON.

Ejemplo: ADMIN consulta `GET /api/reservas/51/comprobante?numeroVersion=1`. El servicio autoriza y devuelve exactamente la versión 1. Si después aparece una versión 2, aprobar usando versión 1 devuelve 409. El archivo privado es inmutable y puede transmitirse al terminar la lectura.

## 4. Cómo se ejecutan los casos de uso

### 4.1. Creación — coordinador

```mermaid
sequenceDiagram
    participant C as ReservaController
    participant W as Workflow
    participant R as ReservaService
    participant P as PagoService
    C->>W: crear(clienteId, datos, comprobante)
    W->>R: bloquearSalidaParaCreacion(salidaId)
    Note over W: Captura ahora desde Clock
    W->>R: crearPendiente(...)
    Note over R: Valida fecha, precio y cupos bajo bloqueo
    R-->>W: Reserva con ID
    W->>P: registrarPagoInicial(reservaId,...)
    Note over P: Guarda archivo, pago y versión 1
    W-->>C: ReservaDetalleResponse
```

Todo dentro de una transacción. Solo responder 201 después del commit. Si falla el comprobante, el pago o el commit, no queda reserva incompleta ni archivo nuevo (aplicar compensación).

### 4.2. Resto de operaciones

Para las escrituras integradas, obtener actor del contexto de seguridad, bloquear salida → reserva → pago → comprobante, obtener `ahora` del Clock y revalidar. Si la retención es efectiva por llegada de la salida, materializarla cuando corresponda en una operación exitosa; no retener si ya ocurrió vencimiento ordinario.

| Caso | DV1 | DV2 | Resultado |
|---|---|---|---|
| Aprobar | `confirmarReserva(..., false, ...)` | `aprobarPago` | CONFIRMADA / APROBADO |
| Observar | `observarReserva` | `observarPago` | OBSERVADA / RECHAZADO |
| Reenviar | `validarReenvio` y `registrarReenvio` | `reemplazarComprobante` | PENDIENTE / EN_REVISION; versión 2 |
| Retener | `retenerReserva` | Sin cambio | Mantener estado y cupos |
| Resolver confirmando | `confirmarReserva(..., true, ...)` | `resolverPago` | CONFIRMADA / APROBADO |
| Resolver sin abono | `cancelarSinAbono` | `resolverPago` | CANCELADA / RECHAZADO |
| Vencer | `procesarLimites` | Sin cambio | VENCIDA / RECHAZADO |

Precondiciones que no se pueden omitir:

- Aprobar: PENDIENTE / EN_REVISION, versión actual en revisión, antes de salida, sin retención efectiva. Si retenida, usar resolver.
- Observar: PENDIENTE / EN_REVISION, versión actual en revisión. Puede hacerse al llegar la salida, pero sin abrir plazo y con retención.
- Reenviar: propietario, OBSERVADA / RECHAZADO, versión 1 rechazada, antes del plazo efectivo y `reenvioUtilizado=false`. Mantener retención previa.
- Resolver: reserva abierta retenida, versión actual, justificación; confirmar con abono íntegro y único antes de salida; cancelar solo con ausencia de cualquier dinero correspondiente a la reserva (ni parcial ni excedente) constatada por ADMIN. Si hay dudas, importe distinto del total o dinero recibido sin servicio, no cerrar.
- No editar pagos aprobados ni reabrir reservas finales. El estado del comprobante actual coincide con Pago (excepto DEVUELTO, que no se usa).

### 4.2.1. Ejemplo de principio a fin — reserva 51

La siguiente secuencia corresponde a una observación ordinaria y un segundo rechazo. Cada fila es una operación separada.

| Fecha / acción | Reserva (DV1) | Pago (DV2) | Versión | Cupos disponibles |
|---|---|---|---|---|
| 25/12 09:00: crear | PENDIENTE | EN_REVISION | 1 | 13 |
| 25/12 10:00: observar | OBSERVADA | RECHAZADO | 1 | 13 |
| 25/12 16:00: reenviar | PENDIENTE | EN_REVISION | 2 | 13 |
| 26/12 15:00: segundo rechazo | OBSERVADA, retenida | RECHAZADO | 2 | 13 |
| 26/12 17:00: verificar pago completo y resolver | CONFIRMADA | APROBADO | 2 | 13 |

Si en el último paso ADMIN verifica que no hubo abono, la alternativa es `CANCELADA / RECHAZADO` y quedan 15 cupos. Si hay dudas o dinero recibido sin servicio, no cierra el caso. El segundo rechazo no crea un tercer intento.

### 4.3. Ejemplo de código del coordinador

```java
@Transactional(isolation = Isolation.READ_COMMITTED)
public PagoRevisionResponse observar(Long reservaId, Long adminId,
                                      ObservarPagoRequest datos) {
    // adminId viene del JWT. Validar rol ADMIN en esta entrada.
    Reserva r = reservaService.bloquearParaOperacion(reservaId);
    Pago p = pagoService.bloquearPago(reservaId);
    LocalDateTime ahora = LocalDateTime.now(clock)
                                      .truncatedTo(ChronoUnit.SECONDS);
    // Cada servicio revalida estado y las reglas de su dominio.
    pagoService.observarPago(p, datos.numeroVersion(), datos.motivo(),
                             adminId, ahora);
    reservaService.observarReserva(r, adminId, datos.requiereRevisionManual(),
                                   datos.motivo(), ahora);
    // Helper del coordinador: combina resumen DV2 e indicadores DV1.
    return construirRevision(r, adminId, true, ahora);
}
```

Ejemplo de secuencia, no clase completa. `construirRevision` obtiene el resumen y utiliza calcularIndicadores(r, pago, actorId, esAdmin, ahora) de DV1. El actor y esAdmin se validan contra contexto autenticado. Si falla el segundo servicio, se revierte el primero. La transacción se abre en el método público llamado desde el controller; los servicios de dominio participan en ella, sin `REQUIRES_NEW`. Para retención independiente y scheduler, DV1 abre su propia transacción por reserva.

### 4.4. Plazos y retención — única fuente DV1

```mermaid
flowchart TD
    A[Primera observación] --> B[Guardar ahora + 24 h]
    B --> C{Qué límite llega primero?}
    C -->|24 h antes de salida| D{Retención activa?}
    D -->|No| E[VENCIDA - libera cupos]
    D -->|Sí| F[Mantiene cupos]
    C -->|Salida antes o igual a 24 h| F
```

- El diagrama presupone que no hubo reenvío. Los candidatos del scheduler y limpieza del plazo al llegar la salida se definen en Reservas v2.3, sección 4.4, incluso para retenidas con plazo persistido. DV1 guarda el plazo original de 24 h; el efectivo es el menor entre ese plazo y las 00:00 del día de salida. No hay campo de causa del límite.
- Segundo rechazo o llegada de salida sin vencimiento ordinario previo: retención automática. ADMIN también puede marcar retención al observar o posteriormente, si aún ocupa cupos. No se elimina al reenviar.
- Una observada ordinaria vencida libera cupos desde el plazo, incluso antes del scheduler. Nunca retenerla tarde ni reabrirla. Retención activa o límite por salida (incluida igualdad) conserva cupos.
- `reenvioUtilizado` es booleano; se activa una sola vez y no se reinicia. DV2 no almacena este dato ni calcula plazos.
- No cambiar fecha de salida si tiene reservas; no reducir capacidad por debajo de ocupación efectiva. Coordinar disponibilidad, capacidad y cambios concurrentes con el módulo Paquetes.

## 5. Consistencia, archivos y migraciones

### 5.1. Orden de bloqueos

```mermaid
flowchart LR
    S[SalidaProgramada] --> R[Reserva] --> P[Pago] --> C[PagoComprobante]
```

- `PESSIMISTIC_WRITE`, adquirir solo los necesarios y no invertir el orden. Si Paquetes necesita bloqueo adicional, va antes de Salida en todas las operaciones pertinentes. Crear bajo bloqueo de salida antes de consultar ocupación.
- Usar una sola transacción MySQL para las escrituras integradas, incluyendo historial. Usar `@Transactional(isolation = Isolation.READ_COMMITTED)` en escrituras integradas y en retener/procesarLimites. Verificar con MySQL real que las lecturas bajo bloqueo son actuales; no abrir transacciones REQUIRES_NEW. Releer datos bajo bloqueo y usar excepciones que provoquen rollback.
- En aprobación, `UNIQUE(cuenta_receptora, referencia_operacion)` en pagos impide aplicar el mismo movimiento real dos veces, incluso en distintas salidas. La agencia debe confirmar alias de cuenta y referencias inequívocas dentro de la cuenta; si no identifica inequívocamente el abono, no aprobar. El importe recibido en el DTO debe igualar el total congelado; no persistir una copia. Cuenta y referencia se escriben juntas únicamente al aprobar.
- `UNIQUE(reserva_id)` en pagos; `UNIQUE(pago_id, numero_version)` y versión 1–2 en comprobantes. Sin borrar historial en cascada. La primera revisión se conserva si luego hay resolución excepcional.

### 5.2. Archivos (DV2)

Guardar imagen en carpeta privada configurable y persistente.

Validar extensión, MIME y contenido real; generar nombre aleatorio en servidor con extensión canónica .jpg, .png o .webp según el contenido. Obtener MIME al leer con mapeo fijo; validar tamaño al subir y consultar Files.size si es necesario. No guardar tipo_mime ni tamano_bytes.

Registrar compensación del archivo nuevo al escribirlo dentro de la transacción (`TransactionSynchronization.afterCompletion` si no hubo commit); limpiar escrituras parciales si falla el almacenamiento.

Nunca borrar versión anterior.

Si falla limpieza, registrar para revisión.

No garantiza atomicidad del sistema de archivos ante caída abrupta del proceso.

**Ejemplo de fallo:** DV1 crea temporalmente la reserva 51 dentro de la transacción. DV2 escribe la imagen y falla el insert de Pago. La transacción revierte la reserva y DV2 elimina la imagen recién escrita mediante la compensación descrita. No se elimina ningún archivo histórico. El cliente no recibe 201.

### 5.3. Flyway y propiedad de tablas

```mermaid
flowchart LR
    R[reservas - DV1] --> D[reserva_decisiones - DV1]
    R --> P[pagos - DV2] --> C[pago_comprobantes - DV2]
```

Orden de scripts (N = última versión real de Flyway):

| Orden | Script ilustrativo | Dueño |
|---|---|---|
| N+1 | `create_reservas.sql` | DV1 |
| N+2 | `create_reserva_decisiones.sql` | DV1 |
| N+3 | `create_pagos.sql` | DV2 |
| N+4 | `create_pago_comprobantes.sql` | DV2 |

Usar las columnas de las especificaciones v2.3 (11 + 6 + 5 + 10 = 32), sin duplicar tablas ni modificar migraciones aplicadas. Si ya existe el modelo anterior, validar y conservar el alias canónico, el historial por versión y la resolución de DV1 antes de eliminar columnas; no descartar datos divergentes. Si ya existe el historial de 8 campos, respaldar y revisar los estados históricos antes de quitar esas dos columnas con una nueva migración; conservar las decisiones existentes. Verificar FK reales a usuarios y salidas, números disponibles y motor MySQL.

## 6. Errores y seguridad

| HTTP | Caso |
|---|---|
| 400 | Datos inválidos, motivo vacío, archivo faltante/vacío/corrupto |
| 401 | JWT ausente o inválido |
| 403 | Rol/propiedad insuficientes o historial no autorizado |
| 404 | Recurso o archivo inexistente |
| 409 | Precio cambió, cupos insuficientes, salida no elegible, estado/plazo/versión incompatible, reenvío agotado, importe no coincide o abono repetido |
| 413 | Archivo supera 5 MiB |
| 415 | Formato no permitido |
| 500 | Fallo interno, sin detalles privados |

Reutilizar `GlobalExceptionHandler`, autenticación y convenciones existentes.

Propuesta de códigos de negocio (si el handler los admite): `PRECIO_CAMBIADO`, `CUPOS_INSUFICIENTES`, `SALIDA_NO_ELEGIBLE`, `PLAZO_RESERVA_CERRADO`, `VERSION_COMPROBANTE_INCOMPATIBLE`, `ABONO_REUTILIZADO`.

Traducir violaciones de restricciones conocidas a 409; no convertir indiscriminadamente todos los errores SQL.

El frontend orienta al cliente al canal de la agencia si ya pagó y no logra reservar.

Verificar propiedad y rol antes de leer archivos o ejecutar cambios. En imagen, ComprobanteConsultaService (DV2) ejecuta `verificarAcceso` de DV1 y `obtenerComprobante(reservaId, numeroVersion, esAdmin)` de DV2 dentro de una lectura readOnly REPEATABLE_READ. El booleano viene del JWT. DV2 verifica la versión actual en esa lectura: null = actual; cliente que pide otra versión recibe 403; ADMIN que pide versión inexistente, 404; valores fuera de 1–2, 400. ADMIN debe pedir explícitamente la versión indicada en el detalle y enviar ese mismo numeroVersion al decidir. Los archivos son inmutables; se pueden transmitir tras cerrar la lectura. No inyectar ReservaService en PagoServiceImpl. No recibir actorId del body ni exponer datos sensibles, rutas o motivos internos al cliente.

## 7. Trabajo en paralelo y entrega

### 7.1. Orden de trabajo

```mermaid
flowchart TD
    A[Ambos: ratificar contrato y publicar base compilable] --> R[DV1: Reservas y scheduler]
    A --> P[DV2: Pagos y comprobantes]
    R --> I[Integrar coordinador - DV1 con revisión DV2]
    P --> I
    I --> T[Pruebas conjuntas y PR]
```

| Etapa | DV1 | DV2 |
|---|---|---|
| Base común | Entidades Reserva, enums, interfaz ReservaService, migraciones DV1 | Entidades Pago, enums, DTOs, interfaz PagoService y migraciones DV2 |
| Paralelo | Cupos, estados, plazos, listados | Archivos, estados financieros, versiones, resúmenes |
| Integración | Implementar coordinador y respuestas | Revisar coordinador y aportar casos de prueba |
| Entrega | PR Reservas | PR Pagos |

**Preparación:** fusionar primero las interfaces, sus tipos referenciados (entidades, enums y DTOs) y las migraciones acordadas en `develop` o la rama compartida. Esta base debe compilar; una interfaz sola no crea un bean Spring. Si aún faltan implementaciones, no activar controllers/coordinador que las inyecten ni publicar una aplicación incompleta.

**Desarrollo:** crear `feature/reservas` y `feature/pagos` desde esa base. Cada compañero implementa su interfaz en `impl/` y prueba su lógica con JUnit/Mockito, sin iniciar el contexto completo si falta el otro servicio.

```java
@ExtendWith(MockitoExtension.class)
class ReservaPagoWorkflowServiceTest {
    @Mock ReservaService reservaService;
    @Mock PagoService pagoService;
    @Mock ReservaConsultaService reservaConsultaService;
    // Configurar Clock fijo e instanciar el coordinador para las pruebas.
}
```

**Integración:** fusionar las dos implementaciones reales y habilitar los consumidores; integrar primero crear reserva + pago + versión 1 (incluido rollback) sin esperar el resto de casos; verificar el arranque de Spring y las pruebas conjuntas. No usar mocks productivos, implementaciones vacías ni retornos ficticios para ocultar dependencias faltantes.

Cambios de contrato, seguridad global y Flyway se acuerdan antes de modificar; no editar archivos del otro sin coordinación.

**Ejemplo de trabajo sin esperar al compañero:** DV1 publica `ReservaService` y DV2 publica `PagoService`, junto a los tipos que usan.

Ambos crean sus ramas desde esa misma base.

DV1 puede probar `crearPendiente` sin un pago real; para probar el coordinador, configura mocks de las dos interfaces.

DV2 prueba el almacenamiento y el pago con sus propios repositorios simulados.

Cuando las implementaciones reales estén disponibles, se prueban juntas contra MySQL.

**No confundir:** el mock permite pruebas unitarias, pero no reemplaza las migraciones ni la implementación real en una aplicación desplegada.

### 7.2. Pruebas conjuntas indispensables

| Prueba | Resultado esperado |
|---|---|
| Crear correctamente / falla archivo o commit | Reserva + pago + versión 1 o rollback y limpieza |
| Dos clientes compiten por último cupo | Solo uno registra; sin sobreventa |
| Dos aprobaciones del mismo movimiento | Solo una aprueba; la otra 409 |
| Aprobar, observar y reenviar | Estados sincronizados; versión correcta, máximo 2 |
| Revisión con versión antigua | 409 sin modificar registros |
| Vencimiento ordinario y scheduler tardío | Cupos liberados y una decisión de vencimiento |
| Límite de salida, segundo rechazo o retención previa | Cupos conservados; no confirmar ni reenviar después de salida |
| Resolver retenida | Confirmar a tiempo o cancelar sin abono, conserva historial; con dudas no cerrar |
| Reenvío concurrente con vencimiento/observación | Una transición compatible, sin duplicar archivos/versiones |
| Retención HTTP repetida o fallo al construir detalle | 409 sin nueva decisión / rollback de retención y decisión |
| Lectura de imagen autorizada y versión explícita | Una lectura consistente; archivo y MIME correctos, sin rutas |
| JWT, propietario e historial ADMIN | 401/403 donde corresponda; sin datos sensibles al cliente |

Probar reglas con JUnit/Mockito y Clock fijo; verificar concurrencia, constraints y rollback con MySQL real. No se requiere probar devoluciones porque no se implementan.

### 7.3. Acuerdos que deben ratificarse antes de empezar

- [ ] Publicar las dos interfaces, cinco firmas del coordinador, firmas de las entradas de consulta y retención, DTOs exactos y enums con sus propietarios; DV1 dueño del coordinador, DV2 revisa.
- [ ] Verificar esquema real, clases de Usuario y Paquetes/Salidas, campos de precio/fecha/capacidad, fuente única de disponibilidad, y bloqueo de cambios concurrentes con Paquetes. Confirmar números Flyway reales.
- [ ] Confirmar alias de CuentaReceptora y referencias únicas por cuenta, canonicalización y collation; si un movimiento no se identifica sin dudas, no aprobar y retener.
- [ ] Confirmar configuración Clock Lima, aislamiento MySQL y convenciones de seguridad/errores existentes; probar concurrencia y rollback.
- [ ] Confirmar almacenamiento persistente privado, límite multipart y formatos de imagen reales (incluido soporte WEBP); canal oficial de atención de agencia.
- [ ] Publicar base común compilable; probar individualmente con mocks y luego integrar creación y demás operaciones. No usar implementaciones falsas productivas.

**Criterio de precedencia:** documento funcional v1.9 para reglas de negocio; especificaciones v2.3 para sus tablas y endpoints; contrato v1.7 para firmas Java, DTOs, coordinación y transacciones. Una vez ratificado, este contrato prevalece en firmas, DTOs y coordinación compartida; actualizar las referencias discrepantes de los documentos individuales. No se ha inspeccionado el repositorio ni ejecutado pruebas de implementación: validar compatibilidad antes de integrar.
