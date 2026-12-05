# VIVAAIR — Especificación técnica del backend de Gestión de Paquetes Turísticos

**Versión:** 1.0 | **Sprint:** 2 | **Responsable:** DV3 (Paquetes)  
**Tecnologías:** Java, Spring Boot, Spring Security, JWT, Spring Data JPA, MySQL, Flyway y Angular.  
**Documentos relacionados:** Adenda Paquetes–Reservas v1.0, Reservas v2.3, Pagos v2.3 y Contrato Reservas–Pagos v1.7.  
**Base:** documento inicial de Gestión de Paquetes y decisiones funcionales 01–24 acordadas con el PO. Las decisiones posteriores prevalecen sobre el documento inicial.

## 1. Definición, objetivo y alcance

### 1.1 Definición y objetivo

Un paquete turístico es una oferta comercial de la agencia que agrupa un destino principal, un precio por persona, servicios de proveedores, actividades por día y una o varias salidas programadas.

El módulo permite al administrador registrar y comercializar paquetes completos, consultar su información, agregar nuevas fechas y retirar ofertas del catálogo. El visitante puede explorar las ofertas publicadas, conocer su itinerario y consultar la disponibilidad real antes de reservar.

**Valor:** una misma oferta se reutiliza para distintas fechas de viaje, sin duplicar su información.

### 1.2 Responsabilidades y alcance

| Incluido en Sprint 2 | Fuera del alcance |
|---|---|
| Crear paquete completo, con imagen y salidas, directamente PUBLICADO | Guardar/publicar borradores (estado reservado) |
| Listar, buscar, filtrar y consultar detalle administrativo | Editar información, precio, itinerario, servicios o imagen |
| Asociar destino y relaciones proveedor-servicio existentes | Crear/administrar destinos, proveedores o servicios |
| Agregar salidas a paquetes publicados | Editar, cancelar o eliminar salidas |
| Desactivar paquetes publicados | Reactivar o eliminar paquetes |
| Catálogo público y consulta de cupos reales | Precios por temporada, promociones, descuentos, galerías |
| Mostrar servicios incluidos e itinerario | Disponibilidad automática de proveedores, scheduler de Paquetes |

Paquetes no crea reservas, no registra pagos y no calcula ocupación mediante lógica propia. DV1 es responsable de Reservas y del servicio compartido de disponibilidad; DV2 es responsable de Pagos. El frontend consume los contratos HTTP, sin manipular cupos ni estados internos.

### 1.3 Historias de usuario

| Código | Historia de usuario |
|---|---|
| HU-PT01 | Como ADMIN, quiero registrar un paquete completo para comercializarlo inmediatamente. |
| HU-PT02 | Como ADMIN, quiero asociar servicios de proveedores existentes para organizar el viaje. |
| HU-PT03 | Como ADMIN, quiero describir las actividades de cada día para informar al cliente. |
| HU-PT04 | Como ADMIN, quiero registrar fechas iniciales y agregar nuevas salidas para reutilizar la oferta. |
| HU-PT05 | Como ADMIN, quiero listar, buscar y consultar paquetes para administrar las ofertas. |
| HU-PT06 | Como ADMIN, quiero desactivar un paquete para detener nuevas ventas sin cancelar viajes contratados. |
| HU-PT07 | Como visitante, quiero explorar los paquetes publicados para conocer la oferta turística. |
| HU-PT08 | Como visitante, quiero consultar el detalle, precio, fechas y cupos reales para decidir si reservar. |

## 2. Flujo y reglas de negocio

### 2.1 Creación

Angular mantiene temporalmente los datos de los tres pasos; no existen registros parciales ni endpoints para guardar cada paso.

1. Información general e imagen: nombre, subtítulo opcional, descripción, destino, precio por persona, duración en días e imagen obligatoria.
2. Servicios e itinerario: seleccionar combinaciones proveedor-servicio existentes y escribir una descripción por cada día.
3. Salidas: registrar una o más fechas con cupos por persona.
4. Finalizar: enviar JSON e imagen mediante multipart/form-data. El backend valida todo, almacena el archivo y registra las cuatro tablas en una transacción SQL. Si falla, no queda un paquete parcial; compensar el archivo nuevo.

```mermaid
flowchart TD
    A[Información e imagen] --> B[Servicios e itinerario]
    B --> C[Salidas programadas]
    C --> D[POST /api/paquetes]
    D --> E{Datos válidos?}
    E -->|Sí| F[Registrar PUBLICADO]
    E -->|No| G[Error sin registros parciales]
```

### 2.2 Estados del paquete y salida

| Estado de paquete | Significado | Sprint 2 |
|---|---|---|
| BORRADOR | Oferta aún no publicada | Solo reservado en enum, no se crea ni se publica |
| PUBLICADO | Visible en catálogo, puede admitir reservas | Estado inicial asignado por backend |
| INACTIVO | Retirado de catálogo y sin nuevas reservas | Se alcanza al desactivar PUBLICADO |

```mermaid
stateDiagram-v2
    [*] --> PUBLICADO: Crear completo
    PUBLICADO --> INACTIVO: Desactivar
```

No se implementa transición a BORRADOR, reactivación ni eliminación. El estado INACTIVO no cancela salidas ni reservas previas; los clientes pueden corregir comprobantes y ADMIN puede revisar pagos según las reglas existentes de Reservas/Pagos. No consultar el estado comercial para impedir esas operaciones sobre reservas existentes.

| Estado de salida | Sprint 2 |
|---|---|
| DISPONIBLE | Estado inicial; no implica necesariamente cupos libres o plazo vigente |
| CANCELADA | Reservado en enum para el futuro; no existe operación de cancelación |

No hay transiciones automáticas ni scheduler en Paquetes. Un paquete sin próximas salidas sigue PUBLICADO.

### 2.3 Reglas de negocio

| Código | Regla |
|---|---|
| RN-PT01 | Solo ADMIN registra, consulta administración, agrega salidas y desactiva. |
| RN-PT02 | Un destino existente y activo al crear; no duplicar entidades de otros módulos. |
| RN-PT03 | Precio positivo en soles por persona; mismo para todas las salidas. No editarlo en Sprint 2. |
| RN-PT04 | Mínimo una asociación proveedor-servicio existente y elegible al crear: proveedor activo y servicio activo si maneja estado. No repetir la asociación. Se admiten varios proveedores para un servicio. |
| RN-PT05 | Exactamente una descripción no vacía por cada día 1..duracionDias; sin días duplicados. |
| RN-PT06 | Cada salida se programa desde hoy + 2 días calendario inclusive, en America/Lima, tanto en creación como al agregar. |
| RN-PT07 | Noches = días - 1; retorno = fechaSalida + días - 1. No almacenarlos ni recibirlos en requests. |
| RN-PT08 | Cupos totales > 0; cada persona ocupa un cupo; no almacenar cupos disponibles. |
| RN-PT09 | No duplicar fecha de salida dentro del mismo paquete. |
| RN-PT10 | Solo PUBLICADO visible al público; mostrar salidas futuras DISPONIBLE, incluso agotadas o con reservas cerradas. |
| RN-PT11 | La creación exige todos los datos, excepto subtítulo, imagen válida y mínimo una salida elegible. El backend asigna PUBLICADO; no recibe estado inicial. |
| RN-PT12 | Reservas se asocia a una salida, toma precio del paquete y valida capacidad dentro de su transacción. |
| RN-PT13 | Agregar salida solo a PUBLICADO; no editar ni cancelar salidas existentes. |
| RN-PT14 | Desactivar PUBLICADO sin cancelar viajes, reservas ni pagos. No reactivar en Sprint 2. |
| RN-PT15 | Destinos/proveedores/servicios pueden desactivarse sin cambiar paquetes existentes; no pueden seleccionarse al crear nuevos paquetes. Proteger asociaciones referenciadas contra eliminación física. |
| RN-PT16 | La web muestra nombres de servicios únicos, sin proveedores ni datos privados. ADMIN consulta las asociaciones completas. |

Ejemplo: si hoy es 10/12/2026, la fecha mínima registrable es 12/12/2026. Para un viaje de 3 días desde 12/12, retorno 14/12 y 2 noches. La última fecha para reservar esa salida es 10/12 inclusive. No confundir noches o fecha de retorno con los plazos de reserva.

## 3. Modelo de datos

Cuatro tablas nuevas, 22 campos. Las PK son BIGINT AUTO_INCREMENT; las FK obligatorias son NOT NULL. Reutilizar las tablas existentes de destinos y proveedor-servicio; comprobar nombres, tipos de ID y restricciones reales antes de migrar. No borrar dependencias por cascada.

### 3.1 `paquetes` (10 campos)

| Campo | Tipo | Restricción |
|---|---|---|
| id | BIGINT | PK |
| destino_id | BIGINT | FK a destino, NOT NULL |
| nombre | VARCHAR(150) | NOT NULL |
| subtitulo | VARCHAR(150) | NULL |
| descripcion | TEXT | NOT NULL |
| precio | DECIMAL(10,2) | NOT NULL, > 0 |
| duracion_dias | INT | NOT NULL, >= 1 |
| imagen_principal | VARCHAR(500) | NOT NULL (Sprint 2), referencia interna |
| estado | VARCHAR(20) | NOT NULL, enum como STRING |
| fecha_creacion | DATETIME | NOT NULL, asignado por backend en Lima |

No se guarda `duracion_noches`. Para el futuro soporte de borradores, revisar si `imagen_principal` deberá admitir NULL; no se habilita ahora.

### 3.2 `paquete_servicios` (3 campos)

| Campo | Tipo | Restricción |
|---|---|---|
| id | BIGINT | PK |
| paquete_id | BIGINT | FK a paquetes, NOT NULL |
| proveedor_servicio_id | BIGINT | FK a asociación existente, NOT NULL |

UNIQUE(paquete_id, proveedor_servicio_id). La asociación existente se presupone con ID propio, proveedor_id y servicio_id. No duplicar servicio_id/proveedor_id en la nueva tabla. Proteger eliminación y no reasignar el par proveedor-servicio referenciado a otra combinación. Confirmar que el módulo existente no borra y recrea asociaciones usadas al editar un proveedor; si lo hace, coordinar un ajuste mínimo para conservar las referenciadas. No se cambia su regla de desactivación.

### 3.3 `paquete_itinerarios` (4 campos)

| Campo | Tipo | Restricción |
|---|---|---|
| id | BIGINT | PK |
| paquete_id | BIGINT | FK a paquetes, NOT NULL |
| numero_dia | INT | NOT NULL, >= 1 |
| descripcion | TEXT | NOT NULL |

UNIQUE(paquete_id, numero_dia). Validar en Service que cada día sea <= duración y que no falte ninguno.

### 3.4 `salidas_programadas` (5 campos)

| Campo | Tipo | Restricción |
|---|---|---|
| id | BIGINT | PK |
| paquete_id | BIGINT | FK a paquetes, NOT NULL |
| fecha_salida | DATE | NOT NULL |
| cupos_totales | INT | NOT NULL, > 0 |
| estado | VARCHAR(20) | NOT NULL, enum como STRING |

UNIQUE(paquete_id, fecha_salida). No guardar `fecha_retorno`, `cupos_disponibles` ni `permite_reservar`. Validar restricciones de dominio en Service y usar CHECK cuando la versión de MySQL lo soporte efectivamente. FK de reservas.salida_id apunta aquí. No modificar duración de un paquete con salidas registradas en futuras implementaciones sin rediseñar la conservación de condiciones históricas.

```mermaid
erDiagram
    destinos ||--o{ paquetes : destino
    paquetes ||--o{ paquete_servicios : incluye
    proveedor_servicios ||--o{ paquete_servicios : vincula
    proveedores ||--o{ proveedor_servicios : ofrece
    servicios ||--o{ proveedor_servicios : clasifica
    paquetes ||--o{ paquete_itinerarios : describe
    paquetes ||--o{ salidas_programadas : programa
    salidas_programadas ||--o{ reservas : recibe
```

## 4. Lógica de negocio

### 4.1 Crear y agregar salidas

- Validar DTO y sus listas anidadas. Rechazar nombres/descripciones vacíos, precio fuera de DECIMAL(10,2), fechas fuera del plazo, IDs inexistentes, listas vacías, duplicados y días faltantes.
- La validez de destino/proveedor/servicio se comprueba al registrar el paquete. Su desactivación posterior no altera los paquetes existentes ni impide por sí sola agregar salidas a un paquete publicado (responsabilidad administrativa acordada).
- Validar imagen antes de publicar. Generar referencia interna y guardar; crear paquete y relaciones con estado PUBLICADO, salidas DISPONIBLE. Usar una transacción con rollback y compensación de archivo.
- Agregar salida: bloquear paquete, releer estado y fecha actual, validar PUBLICADO, fecha mínima y unicidad; crear salida DISPONIBLE. Devolver disponibilidad calculada, no contador persistido.
- Desactivar: bloquear paquete, validar PUBLICADO y cambiar a INACTIVO. Rechazar transición no permitida o repetición con 409; no tocar reservas, pagos ni salidas.

### 4.2 Cálculos y catálogo

```java
int duracionNoches = duracionDias - 1;
LocalDate fechaRetorno = fechaSalida.plusDays(duracionDias - 1L);
LocalDate fechaMinima = LocalDate.now(clock).plusDays(2);
```

Clock compartido configurado en America/Lima. El valor de `ahora` se obtiene una vez por operación; en escrituras, después del bloqueo pertinente. No usar fechas del navegador para validar.

Usar `DisponibilidadSalidaService` (DV1) según la adenda v1.0. El servicio calcula `cuposTotales`, `cuposDisponibles` y `permiteReservar`. En la web pública, incluir únicamente fechas estrictamente posteriores a hoy y salida DISPONIBLE, ordenar por fecha ascendente. Incluir salidas agotadas o con reservas cerradas. Si no existen, devolver `salidas: []` y mantener el paquete visible. ADMIN consulta todas las salidas, incluidas pasadas.

| En una salida del detalle público | Indicador frontend |
|---|---|
| permiteReservar=true | Disponible |
| permiteReservar=false y cuposDisponibles=0 | Agotado |
| permiteReservar=false y cuposDisponibles>0 | Reservas cerradas |

Si coinciden agotamiento y cierre, se muestra Agotado (convención de presentación; no es un estado persistido). No se garantiza cupo por haberlo visto en el catálogo: DV1 revalida al crear la reserva. La consulta pública deduplica servicios por su ID, sin exponer proveedores ni sus contactos.

### 4.3 Imagen principal

- Archivo obligatorio en la creación, JPG/PNG/WEBP, máximo 5 MiB (5 242 880 bytes). Validar extensión permitida, MIME y contenido real decodificable; no confiar en nombre o Content-Type del cliente. Confirmar soporte WEBP en el entorno Java.
- Directorio configurable y persistente, separado del almacenamiento privado de comprobantes. No BLOB, Base64 ni carpeta estática que exponga archivos sin verificar estado. Generar nombre aleatorio y extensión canónica; resolver rutas bajo el directorio permitido.
- Guardar en MySQL la referencia interna, no ruta absoluta ni URL del servidor. La API devuelve la URL relativa `/api/paquetes/{id}/imagen` (el frontend usa la base del backend).
- La lectura de imagen se autoriza si el paquete está PUBLICADO o el actor es ADMIN. Para cualquier otro caso, 404. Servir binario `Resource` con MIME correcto, `Content-Disposition: inline`, `X-Content-Type-Options: nosniff`, `Cache-Control: no-store`. No revelar ruta interna. El estado de publicación se comprueba en cada solicitud; desactivar no borra la imagen.
- En creación, registrar compensación de archivo nuevo con `TransactionSynchronization.afterCompletion` si no hubo commit; limpiar archivo parcial si falla almacenamiento. Registrar errores de limpieza para revisión. Una transacción SQL no garantiza atomicidad del sistema de archivos ante caída abrupta. Configurar límites multipart coherentes (tamaño de solicitud mayor que el límite de archivo).
- No permitir reemplazar imagen ni habilitar galerías en Sprint 2.

## 5. Endpoints y DTOs

### 5.1 Mapeo HTTP

| Método y endpoint | Acceso | Servicio / método | Éxito |
|---|---|---|---|
| POST /api/paquetes | ADMIN | PaqueteService.crear | 201 detalle ADMIN |
| GET /api/paquetes | ADMIN | PaqueteService.listar | 200 página |
| GET /api/paquetes/{id} | ADMIN | PaqueteService.obtenerDetalle | 200 detalle ADMIN |
| PATCH /api/paquetes/{id}/estado | ADMIN | PaqueteService.cambiarEstado | 200 detalle ADMIN |
| POST /api/paquetes/{id}/salidas | ADMIN | PaqueteService.agregarSalida | 201 salida |
| GET /api/public/paquetes | Público | PaqueteService.listarPublicados | 200 página |
| GET /api/public/paquetes/{id} | Público | PaqueteService.obtenerDetallePublicado | 200 detalle público |
| GET /api/paquetes/{id}/imagen | Público si PUBLICADO, ADMIN cualquier estado | PaqueteService.obtenerImagen | 200 binario |

El último GET explicita el mecanismo de lectura de imagen (no es una operación de edición). En Spring Security autorizar esa ruta GET específica antes de la regla ADMIN de `/api/paquetes/**`; el Service verifica la visibilidad. No abrir los demás endpoints administrativos. Si el proyecto ya tiene una ruta equivalente que cumple estas reglas, acordar y usar una sola, actualizando el contrato con Angular.

### 5.2 DTOs de entrada (Java Records)

```java
public record CrearPaqueteRequest(
    @NotBlank @Size(max = 150) String nombre,
    @Size(max = 150) String subtitulo,
    @NotBlank String descripcion,
    @NotNull @Positive Long destinoId,
    @NotNull @DecimalMin(value = "0.00", inclusive = false)
    @Digits(integer = 8, fraction = 2) BigDecimal precio,
    @NotNull @Positive Integer duracionDias,
    @NotEmpty List<@NotNull @Valid PaqueteServicioRequest> servicios,
    @NotEmpty List<@NotNull @Valid ItinerarioDiaRequest> itinerario,
    @NotEmpty List<@NotNull @Valid SalidaProgramadaRequest> salidas
) {}

public record PaqueteServicioRequest(
    @NotNull @Positive Long proveedorServicioId
) {}

public record ItinerarioDiaRequest(
    @NotNull @Positive Integer numeroDia,
    @NotBlank String descripcion
) {}

public record SalidaProgramadaRequest(
    @NotNull LocalDate fechaSalida,
    @NotNull @Positive Integer cuposTotales
) {}

public record CambiarEstadoPaqueteRequest(@NotNull EstadoPaquete estado) {}

public record PaqueteFiltroRequest(
    String buscar, Long destinoId, EstadoPaquete estado,
    Integer page, Integer size
) {}

public record PaquetePublicoFiltroRequest(
    String buscar, Long destinoId, BigDecimal precioMin,
    BigDecimal precioMax, Integer page, Integer size
) {}
```

Imports de Jakarta Validation, java.time, java.math y java.util según corresponda. Validar campos TEXT según capacidad real de MySQL (bytes de la codificación configurada). Los filtros se normalizan en el servicio/controlador siguiendo convenciones existentes: page=0 y size=10 si faltan; page >= 0, size 1..100, destinoId positivo; precioMin/Max no negativos, máximo >= mínimo, hasta 2 decimales; nombre busca sin distinción de mayúsculas según collation. Filtros administrativos y públicos son independientes; no aceptar estado desde el catálogo. Orden determinista por fechaCreacion DESC, id DESC. Los enum se definen una sola vez:

```java
public enum EstadoPaquete { BORRADOR, PUBLICADO, INACTIVO }
public enum EstadoSalida { DISPONIBLE, CANCELADA }
```

### 5.3 DTOs de respuesta

```java
public record PaqueteResumenResponse(
    Long id, String nombre, String subtitulo, String destino,
    BigDecimal precio, int duracionDias, int duracionNoches,
    String imagenPrincipal, EstadoPaquete estado
) {}

public record PaqueteServicioResponse(
    Long proveedorServicioId, Long servicioId, String servicio,
    Long proveedorId, String proveedor
) {}

public record ServicioIncluidoResponse(Long id, String nombre) {}

public record ItinerarioDiaResponse(int numeroDia, String descripcion) {}

public record SalidaProgramadaResponse(
    Long id, LocalDate fechaSalida, LocalDate fechaRetorno,
    int cuposTotales, int cuposDisponibles, EstadoSalida estado,
    boolean permiteReservar
) {}

public record PaqueteDetalleResponse(
    Long id, Long destinoId, String destino, String nombre, String subtitulo,
    String descripcion, BigDecimal precio, int duracionDias, int duracionNoches,
    String imagenPrincipal, EstadoPaquete estado, LocalDateTime fechaCreacion,
    List<PaqueteServicioResponse> servicios,
    List<ItinerarioDiaResponse> itinerario,
    List<SalidaProgramadaResponse> salidas
) {}

public record PaqueteDetallePublicoResponse(
    Long id, String destino, String nombre, String subtitulo,
    String descripcion, BigDecimal precio, int duracionDias, int duracionNoches,
    String imagenPrincipal, EstadoPaquete estado,
    List<ServicioIncluidoResponse> servicios,
    List<ItinerarioDiaResponse> itinerario,
    List<SalidaProgramadaResponse> salidas
) {}

public record PaquetesPaginaResponse(
    List<PaqueteResumenResponse> content,
    int page, int size, long totalElements, int totalPages
) {}

// Retorno interno; no serializar como JSON.
public record PaqueteImagenResponse(Resource archivo, String tipoMime) {}
```

Fechas ISO `yyyy-MM-dd`, fechaCreacion ISO local en Lima sin offset (convención del backend). `imagenPrincipal` es URL relativa; no exponer entidad JPA. Itinerario por numeroDia ascendente, salidas por fecha ascendente y servicios por ID estable. DTO público separado para no filtrar accidentalmente proveedores.

### 5.4 Crear paquete

`POST /api/paquetes` — multipart/form-data, parte `datos` con Content-Type application/json, parte `imagen` con archivo. Controlador usa `@RequestPart("datos") @Valid CrearPaqueteRequest` y `@RequestPart("imagen") MultipartFile`.

Ejemplo de parte `datos`:

```json
{
  "nombre": "Machu Picchu Clásico",
  "subtitulo": "Descubre la maravilla del mundo inca",
  "descripcion": "Viaje de dos días con alojamiento y transporte",
  "destinoId": 1,
  "precio": 799.00,
  "duracionDias": 2,
  "servicios": [{"proveedorServicioId": 3}, {"proveedorServicioId": 5}],
  "itinerario": [
    {"numeroDia": 1, "descripcion": "Traslado y alojamiento"},
    {"numeroDia": 2, "descripcion": "Visita guiada y retorno"}
  ],
  "salidas": [{"fechaSalida": "2026-12-10", "cuposTotales": 15}]
}
```

Fechas e IDs de ejemplos son ilustrativos; deben ser válidos al ejecutar. No enviar `estado`, `duracionNoches`, `fechaRetorno` ni `cuposDisponibles`. 201 con detalle administrativo; opcional Location `/api/paquetes/{id}` siguiendo convenciones del proyecto.

Ejemplo de detalle administrativo (también GET por ID):

```json
{
  "id": 10,
  "destinoId": 1,
  "destino": "Cusco",
  "nombre": "Machu Picchu Clásico",
  "subtitulo": "Descubre la maravilla del mundo inca",
  "descripcion": "Viaje de dos días con alojamiento y transporte",
  "precio": 799.00,
  "duracionDias": 2,
  "duracionNoches": 1,
  "imagenPrincipal": "/api/paquetes/10/imagen",
  "estado": "PUBLICADO",
  "fechaCreacion": "2026-11-28T10:00:00",
  "servicios": [
    {"proveedorServicioId": 3, "servicioId": 1, "servicio": "Transporte", "proveedorId": 7, "proveedor": "Turismo Express"},
    {"proveedorServicioId": 5, "servicioId": 2, "servicio": "Alojamiento", "proveedorId": 8, "proveedor": "Hotel Andino"}
  ],
  "itinerario": [
    {"numeroDia": 1, "descripcion": "Traslado y alojamiento"},
    {"numeroDia": 2, "descripcion": "Visita guiada y retorno"}
  ],
  "salidas": [{"id": 20, "fechaSalida": "2026-12-10", "fechaRetorno": "2026-12-11", "cuposTotales": 15, "cuposDisponibles": 15, "estado": "DISPONIBLE", "permiteReservar": true}]
}
```

### 5.5 Listados y filtros

- ADMIN: `GET /api/paquetes?page=0&size=10&buscar=machu&estado=PUBLICADO&destinoId=1`
- Público: `GET /api/public/paquetes?page=0&size=10&buscar=machu&destinoId=1&precioMin=200&precioMax=800`

Respuesta 200 de ambos (ADMIN puede incluir cualquier estado existente, público siempre PUBLICADO):

```json
{
  "content": [{"id": 10, "nombre": "Machu Picchu Clásico", "subtitulo": "Descubre la maravilla del mundo inca", "destino": "Cusco", "precio": 799.00, "duracionDias": 2, "duracionNoches": 1, "imagenPrincipal": "/api/paquetes/10/imagen", "estado": "PUBLICADO"}],
  "page": 0,
  "size": 10,
  "totalElements": 1,
  "totalPages": 1
}
```

Paginar con Pageable en DB; evitar paginar en memoria o fetch join de colecciones que rompa paginación. Sin resultados: content vacío, totalElements 0 y totalPages 0. El listado no calcula cupos de cada salida; la disponibilidad se muestra en el detalle.

### 5.6 Detalle público

`GET /api/public/paquetes/10`. Solo PUBLICADO, 404 si no existe o está oculto. Ejemplo consultado antes del cierre:

```json
{
  "id": 10,
  "destino": "Cusco",
  "nombre": "Machu Picchu Clásico",
  "subtitulo": "Descubre la maravilla del mundo inca",
  "descripcion": "Viaje de dos días con alojamiento y transporte",
  "precio": 799.00,
  "duracionDias": 2,
  "duracionNoches": 1,
  "imagenPrincipal": "/api/paquetes/10/imagen",
  "estado": "PUBLICADO",
  "servicios": [{"id": 1, "nombre": "Transporte"}, {"id": 2, "nombre": "Alojamiento"}],
  "itinerario": [
    {"numeroDia": 1, "descripcion": "Traslado y alojamiento"},
    {"numeroDia": 2, "descripcion": "Visita guiada y retorno"}
  ],
  "salidas": [{"id": 20, "fechaSalida": "2026-12-10", "fechaRetorno": "2026-12-11", "cuposTotales": 15, "cuposDisponibles": 6, "estado": "DISPONIBLE", "permiteReservar": true}]
}
```

### 5.7 Desactivar

`PATCH /api/paquetes/10/estado` — JSON:

```json
{"estado": "INACTIVO"}
```

200 con `PaqueteDetalleResponse` actualizado. Única transición habilitada: PUBLICADO -> INACTIVO. Estado válido pero no permitido en la transición: 409. Valor desconocido o nulo: 400. Las salidas conservan sus cupos, pero `permiteReservar=false` para el paquete inactivo.

### 5.8 Agregar salida

`POST /api/paquetes/10/salidas` — JSON:

```json
{"fechaSalida": "2026-12-20", "cuposTotales": 20}
```

201 con `SalidaProgramadaResponse`:

```json
{"id": 21, "fechaSalida": "2026-12-20", "fechaRetorno": "2026-12-21", "cuposTotales": 20, "cuposDisponibles": 20, "estado": "DISPONIBLE", "permiteReservar": true}
```

No se modifica ninguna otra salida. 409 si fecha duplicada o paquete no PUBLICADO.

### 5.9 Errores

| HTTP | Situación |
|---|---|
| 400 | Datos, formato JSON/multipart, filtros, precio, duración, fechas o listas inválidas; imagen faltante |
| 401 / 403 | Sin autenticación / rol insuficiente para administración |
| 404 | Recurso inexistente; paquete oculto en consulta pública o imagen sin acceso |
| 409 | Asociación inactiva, duplicado de salida, transición no habilitada o conflicto de integridad |
| 413 | Archivo o solicitud supera límite |
| 415 | Tipo de imagen no permitido o contenido incompatible |
| 500 | Error inesperado de persistencia/almacenamiento |

Reutilizar formato de error y manejador global existente; no exponer stack trace, datos sensibles ni rutas. Traducir violaciones de UNIQUE/FK conocidas a conflicto cuando corresponda, sin ocultar fallos inesperados.

## 6. Arquitectura e integración

### 6.1 Servicios y responsabilidades

| Componente | Objetivo | Dependencias | Propietario |
|---|---|---|---|
| PaqueteService / PaqueteServiceImpl | Reglas de creación, consulta, desactivación y nuevas salidas | Repositorios, almacenamiento, DisponibilidadSalidaService | DV3 |
| PaqueteImagenStorageService | Validar, guardar, recuperar y compensar archivo | Files/configuración de carpeta | DV3 |
| DisponibilidadSalidaService | Fuente única de cupos y elegibilidad | ReservaRepository y datos de salida/paquete | DV1 |

```mermaid
flowchart TD
    A[PaqueteController] --> P[PaqueteService]
    B[PaquetePublicController] --> P
    P --> I[PaqueteServiceImpl]
    I --> S[PaqueteImagenStorageService]
    I --> D[DisponibilidadSalidaService]
    I --> R[Repositorios Paquetes]
    RS[ReservaServiceImpl] --> D
    D --> RR[ReservaRepository]
    D --> SR[SalidaProgramadaRepository]
```

No crear PaqueteWorkflowService ni interfaces para storage/disponibilidad. No inyectar PaqueteService en DisponibilidadSalidaService ni ReservaService en PaqueteService; evitar ciclos. Los controladores solo reciben HTTP, validan requests, identifican rol, invocan un método y construyen la respuesta HTTP.

### 6.2 Firmas del servicio de Paquetes

```java
public interface PaqueteService {
    PaqueteDetalleResponse crear(CrearPaqueteRequest datos, MultipartFile imagen);
    PaquetesPaginaResponse listar(PaqueteFiltroRequest filtros);
    PaqueteDetalleResponse obtenerDetalle(Long paqueteId);
    PaqueteDetalleResponse cambiarEstado(Long paqueteId, CambiarEstadoPaqueteRequest datos);
    SalidaProgramadaResponse agregarSalida(Long paqueteId, SalidaProgramadaRequest datos);
    PaquetesPaginaResponse listarPublicados(PaquetePublicoFiltroRequest filtros);
    PaqueteDetallePublicoResponse obtenerDetallePublicado(Long paqueteId);
    PaqueteImagenResponse obtenerImagen(Long paqueteId, boolean esAdmin);
}
```

`esAdmin` proviene únicamente del principal autenticado; no se recibe como parámetro HTTP. Autorización de administración por Spring Security y, según convenciones del proyecto, seguridad de método. Storage concreto con operaciones de guardar imagen, recuperar Resource y compensar archivo (nombres internos libres, no contrato entre módulos).

### 6.3 Transacciones y bloqueos

- Escrituras `@Transactional(isolation = Isolation.READ_COMMITTED)`; rollback ante errores. Creación inserta todo en una transacción; agregar y desactivar adquieren bloqueo PESSIMISTIC_WRITE del paquete y revalidan después. No ejecutar bloqueos desde controller.
- Consultas compuestas `@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)` para una vista coherente; no abrir otra transacción independiente al consultar cupos. Al construir respuestas dentro de una escritura, reutilizar la transacción actual.
- Compartir con DV1 el orden Paquete -> SalidaProgramada -> Reserva -> Pago -> Comprobante cuando se necesitan esos bloqueos. La creación de reservas bloquea paquete y salida antes de revisar publicación, precio, cupos y fecha. Las operaciones existentes sobre reservas no dependen del estado comercial del paquete.
- Usar la adenda Paquetes–Reservas v1.0 como contrato de integración: firmas, SQL de ocupación, plazos, orden de locks y pruebas. No se alteran las firmas entregadas de ReservaService, PagoService ni Workflow.

### 6.4 Organización de código

```text
paquete/
  controller/PaqueteController.java
  controller/PaquetePublicController.java
  service/PaqueteService.java
  service/impl/PaqueteServiceImpl.java
  service/PaqueteImagenStorageService.java
  repository/PaqueteRepository.java
  repository/PaqueteServicioRepository.java
  repository/ItinerarioRepository.java
  repository/SalidaProgramadaRepository.java
  entity/PaqueteTuristico.java
  entity/PaqueteServicio.java
  entity/ItinerarioDia.java
  entity/SalidaProgramada.java
  dto/ (records del apartado 5)
  enums/ (EstadoPaquete, EstadoSalida)
```

Adaptar nombres y packages a repositorio real. DV1 define DisponibilidadSalidaService y DisponibilidadSalidaResponse una sola vez en su módulo; DV3 los importa. Reutilizar repositorios existentes para destinos y proveedor-servicio. Usar JPA y proyecciones/consultas apropiadas; evitar consultas innecesarias y N+1 de relaciones. El catálogo calcula disponibilidad solo para salidas del detalle, sin endpoint adicional de cupos.

## 7. Entrega del desarrollador

### 7.1 Orden y coordinación

1. Confirmar esquema real y publicar base compartida: entidades/enums de Paquetes y Salida, contrato de disponibilidad, migración de Paquetes antes de la FK de Reservas. Acordar los números Flyway libres, sin modificar migraciones ya aplicadas.
2. Implementar repositorios y DTOs, creación transaccional con imagen y validaciones de destino/proveedor-servicio.
3. Implementar consultas administrativas, agregar salida y desactivación.
4. Implementar catálogo público, lectura de imagen y disponibilidad real con DV1.
5. Integrar y probar con Reservas y frontend; comunicar contratos y criterios de aceptación.

Trabajar en ramas feature independientes sobre la misma base `develop`. Se pueden usar mocks del servicio de disponibilidad para pruebas unitarias de DV3; no retornar cupos ficticios en producción ni desplegar consultas reales antes de integrar DV1.

### 7.2 Criterios de aceptación y pruebas

| Caso | Resultado esperado |
|---|---|
| ADMIN envía datos e imagen válidos | 201, paquete PUBLICADO, salidas DISPONIBLE, relaciones completas |
| Falta imagen, día, servicio o salida | Error sin registros parciales |
| Destino/proveedor inactivo o asociación inexistente | Error; no se registra paquete |
| Asociaciones o fechas repetidas | Rechazo; UNIQUE protege concurrencia |
| Fallo de almacenamiento o persistencia | Rollback de registros y compensación del archivo nuevo |
| Fecha de salida hoy+1 / hoy+2 | Rechazo / aceptación con Clock fijo Lima |
| Agregar salida a publicado / inactivo | 201 / 409 |
| Desactivar paquete con reservas previas | Oculto, nuevas reservas rechazadas; reservas/pagos existentes intactos |
| Intentar reactivar, editar o crear borrador | No habilitado |
| Consulta pública de paquete agotado/sin salidas | Visible, sin reserva habilitada, lista de salidas según regla |
| Consulta pública de servicios con dos proveedores iguales en servicio | Un servicio, sin datos de proveedores |
| Imagen de publicado/inactivo para visitante y ADMIN | Publicado accesible; inactivo solo ADMIN; sin exponer rutas |
| Filtros, paginación y roles | Resultados correctos, sin acceso administrativo no autorizado |
| Ocupación y cierre de reserva | Mismos resultados que DV1; no sobreventa ni cupos ficticios |
| Desactivación concurrente con creación de reserva | Orden de locks común; reserva previa válida o rechazo tras desactivación |

Probar con JUnit/Mockito, Clock fijo y MySQL real para constraints, transacciones y concurrencia. Validar imagen real de los tres formatos y tamaño exacto. No considerar terminada la funcionalidad integrada sin pruebas con DV1.

### 7.3 Puntos por verificar en el repositorio

- Nombre/PK real de proveedor_servicios y si sus asociaciones se eliminan/recrean. El frontend necesita obtener el ID de asociación al seleccionar servicio y proveedor; reutilizar consultas existentes. Si no lo exponen, acordar una extensión mínima del DTO/consulta existente con su propietario (no duplicar el módulo).
- Entidades, nombres de tablas, convención de paquetes, migraciones libres, JWT/roles, handler de errores, Clock y soporte WEBP. No se ha inspeccionado código real ni ejecutado compilación/pruebas.
- Precisiones técnicas de esta especificación: ruta de lectura binaria de imagen, NOT NULL de imagen durante Sprint 2, contratos exactos de respuesta y orden de listados, prioridad visual Agotado sobre Reservas cerradas. Confirmar con DV3 y frontend antes de fijar código.

**Resultado esperado:** ADMIN registra un paquete publicado y completo, agrega nuevas fechas y lo desactiva cuando corresponda. Los visitantes consultan la oferta, los servicios e itinerario y la disponibilidad real. Reservas consume las salidas de Paquetes sin replicar la lógica de cupos.
