# VIVAAIR | Gestión de Reservas y Pagos

**Sprint 2 · MVP · Versión 1.9**  
**Destinatarios:** DV1 (Reservas) y DV2 (Pagos)

## 1. Objetivo y alcance

Permitir que el cliente reserve cupos de una salida turística, adjunte su comprobante de pago y consulte el resultado de la revisión. El administrador verifica el dinero recibido y confirma u observa la reserva.

El pago se realiza **fuera del sistema** por Yape, Plin o transferencia bancaria. Las devoluciones se implementarán en el **Sprint 3**.

## 2. ¿Qué desarrolla cada compañero?

### Módulo de Reservas — DV1

**Definición:** administra las solicitudes de reserva de clientes para salidas turísticas programadas.

**Objetivo:** garantizar que las reservas se registren respetando la disponibilidad, los precios y los plazos, y que sus estados reflejen correctamente el proceso de revisión.

### Módulo de Pagos — DV2

**Definición:** administra el pago asociado a la reserva y los comprobantes enviados por el cliente.

**Objetivo:** facilitar la verificación manual del dinero recibido, preservar el historial de comprobantes y evitar que un abono se utilice para confirmar más de una reserva.

**Ejemplo conjunto:** una reserva de 2 personas ocupa 2 cupos. Si ADMIN verifica el importe total, se confirma la reserva y se aprueba el pago; si observa el comprobante, se conserva la relación entre ambos registros y se aplican las reglas de corrección.

| DV1 — Reservas | DV2 — Pagos |
|---|---|
| Crear, listar y consultar reservas. | Registrar el pago junto con la reserva. |
| Validar salida, precios y cupos. | Validar, guardar y consultar comprobantes. |
| Gestionar estados, plazos y vencimientos. | Aprobar, observar y gestionar el reenvío. |
| Gestionar retenciones e historial mínimo. | Registrar revisiones y verificar abonos no reutilizados. |

**Ambos:** sincronizar los estados de reserva y pago al crear, revisar, reenviar o resolver casos excepcionales. Cada uno es propietario de su módulo; no duplica ni modifica directamente el dominio del otro.

## 3. Flujo principal y estados

```mermaid
flowchart TD
    A[Cliente elige salida y personas] --> B[Consulta precio y cupos]
    B --> C[Paga fuera del sistema]
    C --> D[Envía solicitud y comprobante]
    D --> E{Datos, precio, cupos y archivo válidos?}
    E -->|No| F[Informar error y orientar a la agencia si ya pagó]
    E -->|Sí| G[Reserva PENDIENTE<br/>Pago EN_REVISION<br/>Cupos retenidos]
    G --> H{ADMIN verifica abono real}
    H -->|Aprueba| I[CONFIRMADA / APROBADO<br/>Cupos ocupados]
    H -->|Observa con motivo| J[OBSERVADA / RECHAZADO]
    J --> K{Puede corregir?}
    K -->|Un reenvío dentro del plazo| G
    K -->|Vencimiento ordinario sin retención| L[VENCIDA / RECHAZADO<br/>Cupos liberados]
    K -->|Segundo rechazo, retención o límite de salida| M[Atención manual<br/>Cupos retenidos]
    classDef ok fill:#dcfce7,stroke:#15803d,color:#14532d
    classDef review fill:#fef3c7,stroke:#b45309,color:#78350f
    classDef closed fill:#f1f5f9,stroke:#64748b,color:#334155
    class I ok
    class G,J,M review
    class F,L closed
```

| Estado de reserva | Estado de pago | Cupos |
|---|---|---|
| PENDIENTE | EN_REVISION | Retenidos |
| OBSERVADA | RECHAZADO | Retenidos si la corrección sigue vigente o requiere atención manual |
| CONFIRMADA | APROBADO | Ocupados |
| VENCIDA | RECHAZADO | Liberados |
| CANCELADA | RECHAZADO | Liberados (solo cierre excepcional sin abono) |

`DEVUELTO` queda reservado para el Sprint 3. La retención es un indicador, no un nuevo estado.

## 4. Reglas indispensables

### 4.1. Reservas y cupos (DV1)

- Solo un CLIENTE autenticado reserva para sí mismo, en una salida DISPONIBLE de un paquete PUBLICADO.
- Se permite reservar hasta **dos días calendario antes de la salida, inclusive**, en hora de Lima.
- Cada persona ocupa un cupo. El backend valida disponibilidad y calcula el total; congela los precios al registrar la reserva.
- Si cambia el precio consultado, no hay cupos o la salida deja de ser elegible, se rechaza la solicitud con 409. Desactivar un paquete no altera reservas existentes.
- No se crean reservas sin pago y comprobante válidos. Las operaciones simultáneas no deben provocar sobreventa ni registros incompletos.

**Ejemplo:** salida el 28 de diciembre, precio S/ 799 por persona. Tres personas pagan S/ 2,397. Pueden reservar hasta el final del día 26. Si hay 15 cupos y 9 están ocupados o retenidos, quedan 6.

### 4.2. Pagos y comprobantes (DV2)

- Un pago por reserva, por el importe total; no se permiten adelantos ni cuotas.
- Comprobante obligatorio: JPG, PNG o WEBP, máximo 5 MiB (5 × 1024 × 1024 bytes), contenido real válido y almacenamiento privado.
- Solo ADMIN aprueba u observa. Debe verificar el movimiento real y el importe; observar exige motivo (máximo 500 caracteres). Una captura no prueba el ingreso del dinero.
- Solo se permite **un reenvío** por el cliente propietario. Puede corregir el método; se conserva el original y su método. Máximo dos versiones.
- No se modifica un pago APROBADO. Un mismo movimiento verificado no puede aprobar dos reservas, incluso simultáneamente. Registrar el identificador estable de la cuenta receptora y la referencia inequívoca del movimiento. Verificar el importe exacto sin almacenarlo nuevamente: el precio total congelado de una reserva aprobada representa el importe aprobado. Una referencia aislada no garantiza unicidad. Los abonos parciales o excedentes se describen en el motivo de observación; las devoluciones requieren reevaluar su registro en Sprint 3.
- Aprobación, observación, reenvío y resolución deben mantener sincronizados los estados de ambos módulos.

### 4.3. Plazos y retención (ambos)

El plazo de corrección termina al cumplirse **24 horas desde la primera observación o a las 00:00 del día de salida**, lo que ocurra primero (America/Lima).

```mermaid
flowchart TD
    A[Primera observación] --> B{Qué límite llega primero?}
    B -->|24 h antes de la salida| C{Retención administrativa activa?}
    C -->|No y sin reenvío| D[VENCIDA<br/>Libera cupos]
    C -->|Sí| E[Revisión manual<br/>Mantiene cupos]
    B -->|Inicio de salida antes o igual a 24 h| E
    classDef review fill:#fef3c7,stroke:#b45309,color:#78350f
    classDef closed fill:#f1f5f9,stroke:#64748b,color:#334155
    class E review
    class D closed
```

| Situación (salida el día 28) | Resultado |
|---|---|
| Observada el 26 a las 14:00 | Corrige antes del 27 a las 14:00. Si no corrige y no hay retención, vence. |
| Observada el 27 a las 10:00 | Corrige antes del 28 a las 00:00. Si no corrige, pasa a atención manual. |
| Segundo comprobante observado | Retención automática, sin nuevo plazo ni tercer envío. |
| PENDIENTE al llegar la salida | Retención; nunca vence por demora de ADMIN. |

El reenvío solo procede en OBSERVADA / RECHAZADO, antes del límite y si aún no se utilizó. Vuelve a PENDIENTE / EN_REVISION, cierra el plazo activo y **no elimina una retención existente**. Al llegar el día de salida no se permite reenviar ni confirmar; si se observa entonces, se retiene sin abrir plazo.

Una observada ordinaria que agotó sus 24 h antes de la salida deja de ocupar cupos aunque el proceso de vencimiento no haya corrido. Si el límite fue la salida (o coincidieron ambos), conserva los cupos. Aplicar esta misma regla al calcular disponibilidad y actualizar vencimientos.

### 4.4. Casos excepcionales

ADMIN puede retener una reserva abierta que todavía ocupa cupos si existen indicios de abono o inconsistencias, con motivo obligatorio. Debe verificar movimientos antes de observar sin retención. Una retención impide liberar cupos automáticamente.

| Resultado de revisión manual | Acción de ADMIN |
|---|---|
| Importe completo verificado, no reutilizado y aún puede brindarse el servicio antes del límite de salida | Confirmar con justificación: CONFIRMADA / APROBADO. |
| Se verifica que no se recibió ningún dinero correspondiente a esa reserva (ni parcial ni excedente) | Cancelar con justificación: CANCELADA / RECHAZADO. |
| Existen dudas sobre el abono | Mantener retención. |
| Hubo dinero recibido pero no puede brindarse el servicio | Mantener retención para atención administrativa y resolución financiera en Sprint 3. No registrar devolución ni cerrar como CANCELADA. |

Confirmar o cancelar cierra la retención y la corrección; no hay desmarcado independiente. No se reabren reservas finales ni se retienen cupos ya liberados. Si se descubre un abono después de vencer, se atiende con la agencia.

**Abono sin reserva:** antes de pagar se avisa que precio y cupos pueden cambiar. Si el cliente pagó y no logra reservar, se le informa el error y se le orienta al canal oficial de la agencia, sin pedirle pagar nuevamente de forma automática. La agencia solicita datos de contacto, viaje, salida, personas, importe, método, comprobante y referencia; verifica y atiende el caso fuera del sistema. No se crea una reserva inválida ni un módulo de tickets.

## 5. Información y permisos

```mermaid
flowchart TD
    R[reservas — DV1<br/>Cliente, salida, personas, precios,<br/>estado, plazo, reenvíos y retención]
    D[reserva_decisiones — DV1<br/>Historial mínimo]
    P[pagos — DV2<br/>Estado, cuenta receptora y referencia]
    C[pago_comprobantes — DV2<br/>Versiones, método, archivos y revisiones]
    R -->|1 a N| D
    R -->|1 a 1| P
    P -->|1 a máximo 2| C
    classDef reserva fill:#dbeafe,stroke:#2563eb,color:#1e3a8a
    classDef pago fill:#ccfbf1,stroke:#0f766e,color:#134e4a
    class R,D reserva
    class P,C pago
```

- **Historial mínimo:** registrar solo retención, confirmación, cancelación y vencimiento (responsable, fecha, motivo y reserva). El responsable, fecha y motivo de una resolución excepcional se conservan aquí, sin duplicarlos en Pagos. No guardar los estados anterior y posterior de cada decisión. El estado actual pertenece a la reserva. No duplicar el historial de revisiones ni crear auditoría avanzada.
- **Comprobantes:** conservar método por versión, fecha de envío, administrador, fecha, resultado y motivo de revisión. Una aprobación excepcional no borra observaciones anteriores.
- **Pantalla de imágenes:** en Sprint 2 se muestra el comprobante actual. ADMIN solicita su versión explícita al revisar; el backend conserva ambos archivos y permite la consulta autorizada por versión. La pantalla para navegar imágenes anteriores se posterga al Sprint 3.
- **CLIENTE:** crea y consulta sus reservas y comprobante actual, ve estados, precio, motivo, plazo, reenvíos disponibles y revisión manual; puede reenviar cuando corresponda.
- **ADMIN:** lista todas las reservas con paginación y filtro por estado, identifica retenciones, consulta detalle, comprobante actual e historial administrativo de decisiones y revisiones, y realiza las decisiones autorizadas. Los listados del cliente también son paginados. No exponer rutas privadas ni datos bancarios sensibles al cliente.

## 6. Criterios de aceptación (entrega conjunta)

| Responsable | Se considera terminado cuando… |
|---|---|
| DV1 | Valida fechas, precios y cupos, conserva importes, lista y consulta con permisos. No hay sobreventa. |
| DV2 | Valida archivos y permisos, conserva hasta dos versiones, verifica abonos y rechaza movimientos reutilizados. |
| Ambos | Se crea reserva + pago + comprobante íntegramente o no queda registro incompleto. |
| Ambos | Aprobar y observar sincroniza estados; se permite un único reenvío oportuno, sin perder el historial. |
| DV1 + DV2 | Los vencimientos ordinarios liberan cupos; las retenciones, segundos rechazos y límites de salida se tratan según la regla anterior, incluso ante operaciones simultáneas. |
| Ambos | ADMIN resuelve casos retenidos con motivo; confirma antes de la salida o cancela únicamente sin abono. Se conserva el historial mínimo. |
| Ambos | Los listados identifican reservas que requieren revisión manual, el cliente entiende el motivo y plazo, y ante un pago sin reserva recibe orientación. |
| Ambos | No hay edición libre de estados, reapertura, cancelación de confirmadas, pagos aprobados modificables ni devoluciones en Sprint 2. |

## 7. Límites y documentos técnicos

**Fuera del Sprint 2:** indicador de urgencia, pantalla de imágenes históricas, devoluciones (incluido su registro), pasarelas, cuotas, adelantos, fechas personalizadas, participantes avanzados, cancelación por el cliente, pre-reservas, conciliación automática, facturación, notificaciones, tickets y auditoría avanzada.

Esta versión reemplaza la v1.8: retira el indicador de urgencia y posterga la pantalla de imágenes históricas al Sprint 3. No cambia el modelo de datos, el flujo de reserva y pago ni las reglas de protección de cupos y abonos. Las rutas HTTP, DTOs, SQL, clases Java, bloqueos, migraciones y pruebas detalladas pertenecen a las especificaciones de DV1 y DV2 y al contrato técnico compartido. Consultar Reservas v2.3, Pagos v2.3 y Contrato de integración v1.7. El canal de atención oficial de la agencia aún debe ser proporcionado por el PO.
