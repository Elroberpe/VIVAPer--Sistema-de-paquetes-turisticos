# API de Servicios para el frontend

[Índice del backend](../README.md)

Esta API permite a una cuenta `ADMIN` crear, listar, consultar, editar, activar y desactivar servicios turísticos. Cada servicio contiene un nombre, una descripción opcional y un estado. Los datos se guardan en la base de datos del backend.

El contrato corresponde al código actual de `main`, commit `99cbe34`. La sección de limitaciones describe los problemas conocidos que deben tenerse en cuenta durante la integración.

## Conexión y autenticación

- Ruta base: `/api/admin/servicios`.
- Backend local por defecto: `http://localhost:8085`.
- Desde Angular, usar rutas relativas `/api/...`: el proxy de desarrollo ya apunta al puerto `8085`.
- Todos los endpoints requieren una cuenta activa con rol `ADMIN` y un JWT válido.
- Los roles `CLIENTE` y `EMPLEADO` reciben `403 Forbidden`. Sin autenticación válida, la respuesta es `401 Unauthorized`.

Encabezados de las solicitudes:

```http
Authorization: Bearer <accessToken>
Accept: application/json
```

Para `POST`, `PUT` y `PATCH`, añadir:

```http
Content-Type: application/json
```

Reutilizar la sesión y el interceptor de autenticación del frontend. El access token se mantiene en memoria; no guardar tokens ni contraseñas en localStorage o sessionStorage. El inicio de sesión y la renovación se explican en [Autenticación](AUTENTICACION.md). Las operaciones de Servicios utilizan el JWT; la obtención del token CSRF y las cookies del flujo de autenticación deben seguir el mecanismo existente.

## Resumen de endpoints

| Método | Ruta | Qué hace | Respuesta exitosa |
|---|---|---|---|
| `POST` | `/api/admin/servicios` | Crea un servicio activo. | `201 Created` y el servicio creado. |
| `GET` | `/api/admin/servicios` | Lista servicios y permite filtrar. | `200 OK` y un arreglo de servicios. |
| `GET` | `/api/admin/servicios/{id}` | Consulta un servicio. | `200 OK` y el servicio. |
| `PUT` | `/api/admin/servicios/{id}` | Reemplaza nombre y descripción. | `200 OK` y el servicio actualizado. |
| `PATCH` | `/api/admin/servicios/{id}/estado` | Activa o desactiva un servicio. | `200 OK` y el servicio actualizado. |

Los parámetros `{id}` representan el `idServicio` devuelto por el backend. Deben ser enteros positivos. No existe un endpoint `DELETE`; la desactivación se realiza con `PATCH`.

## Modelo de respuesta

Las operaciones individuales devuelven el mismo objeto:

```json
{
  "idServicio": 7,
  "nombre": "Transporte turístico",
  "descripcion": "Traslado de viajeros",
  "estado": true
}
```

| Campo | Tipo JSON | Significado |
|---|---|---|
| `idServicio` | Número entero | Identificador generado por el servidor. Usarlo en las rutas de detalle, edición y estado. |
| `nombre` | Texto | Nombre del servicio. |
| `descripcion` | Texto o `null` | Descripción opcional. |
| `estado` | Booleano | `true`: activo. `false`: inactivo. |

Los IDs y los datos de los ejemplos son ilustrativos; utilizar siempre los valores de la respuesta real.

## Crear un servicio

```http
POST /api/admin/servicios
```

### Datos que solicita

```json
{
  "nombre": "Transporte turístico",
  "descripcion": "Traslado de viajeros"
}
```

| Campo | Obligatorio | Validación |
|---|---|---|
| `nombre` | Sí | No puede ser `null`, vacío ni contener solo espacios. Máximo 100 caracteres. No puede repetir el nombre de otro servicio, incluidos los inactivos. |
| `descripcion` | No | Máximo 255 caracteres. Se puede omitir o enviar como `null`. |

El servidor quita los espacios al inicio y al final de ambos textos. Una descripción vacía o con solo espacios se guarda como `null`. Las validaciones de longitud se aplican al texto recibido, antes de quitar los espacios; conviene enviar los textos ya recortados.

La comprobación de nombres duplicados no distingue mayúsculas y minúsculas. No asumir que diferencias de acentos permiten crear nombres distintos: MySQL aplica la intercalación de la tabla.

Enviar únicamente `nombre` y `descripcion`. El servidor genera `idServicio` y asigna `estado: true`; estos campos no se configuran mediante esta operación.

### Qué devuelve

`201 Created` con el objeto completo del servicio creado, usando el modelo de respuesta anterior.

### Errores

- `400`: nombre inválido, límites de longitud excedidos o cuerpo JSON inválido.
- `409`: el nombre ya existe.
- `401`, `403` y `500`: ver la sección de errores comunes.

## Listar y buscar servicios

```http
GET /api/admin/servicios
```

### Parámetros opcionales

| Parámetro | Tipo | Comportamiento |
|---|---|---|
| `nombre` | Texto | Busca una parte del nombre sin distinguir mayúsculas. Elimina espacios exteriores. Vacío o con solo espacios equivale a no filtrar por nombre. |
| `estado` | Booleano | `true`: solo activos. `false`: solo inactivos. Omitido: ambos estados. |

Los filtros se pueden combinar:

```http
GET /api/admin/servicios?nombre=transporte&estado=true
```

Para mostrar todos los estados, omitir `estado`; no enviar la etiqueta visual `Todos`. Usar `true` y `false`, sin comillas en el valor lógico del código del cliente. Angular los serializa como texto en la URL. Codificar los parámetros con `HttpParams` o un mecanismo equivalente.

La consulta actual usa `LIKE` y no escapa `%` ni `_`: estos caracteres funcionan como comodines, en lugar de buscarse literalmente.

### Qué devuelve

`200 OK` con un arreglo directo:

```json
[
  {
    "idServicio": 1,
    "nombre": "Transporte turístico",
    "descripcion": "Traslado de viajeros.",
    "estado": true
  },
  {
    "idServicio": 2,
    "nombre": "Alojamiento",
    "descripcion": "Hospedaje durante el viaje.",
    "estado": true
  }
]
```

La respuesta se ordena por `idServicio` ascendente. Sin coincidencias devuelve `[]` con código `200`.

Actualmente no tiene paginación ni parámetros de ordenamiento. No devuelve `content`, `totalElements` ni `totalPages`. Los parámetros `page`, `size`, `buscar` y `activo` del módulo Usuarios no forman parte de este contrato.

### Errores

Un valor no convertible a booleano, como `estado=incorrecto`, devuelve `400`. También aplican los errores comunes de autenticación, permisos y servidor.

## Consultar un servicio

```http
GET /api/admin/servicios/7
```

### Qué solicita

Solo el ID en la ruta. No lleva cuerpo JSON.

### Qué devuelve

`200 OK` con un objeto del modelo de respuesta. Permite consultar servicios activos e inactivos.

### Errores

- `404`: no existe un servicio con ese ID.
- `400`: el ID no se puede convertir a número, por ejemplo `texto`.
- Los IDs `0` o negativos actualmente provocan `500`; ver limitaciones.
- También aplican los errores comunes.

## Editar un servicio

```http
PUT /api/admin/servicios/7
```

### Datos que solicita

```json
{
  "nombre": "Transporte privado",
  "descripcion": "Traslado de viajeros en vehículo privado"
}
```

Se aplican las mismas validaciones y normalización de textos que al crear. El nombre es obligatorio y puede conservarse si pertenece al mismo servicio. No puede coincidir con el nombre de otro servicio.

`PUT` reemplaza ambos campos. Omitir `descripcion`, enviarla vacía o enviarla como `null` borra la descripción anterior. Para conservarla, enviar su valor actual.

Esta operación conserva `idServicio` y `estado`. Para cambiar el estado, usar el endpoint específico. Se pueden editar servicios activos e inactivos.

### Qué devuelve

`200 OK` con el objeto completo actualizado:

```json
{
  "idServicio": 7,
  "nombre": "Transporte privado",
  "descripcion": "Traslado de viajeros en vehículo privado",
  "estado": true
}
```

### Errores

- `400`: cuerpo o datos inválidos.
- `404`: servicio inexistente.
- `409`: otro servicio ya tiene ese nombre.
- También aplican los errores comunes y la limitación sobre IDs no positivos.

## Activar o desactivar un servicio

```http
PATCH /api/admin/servicios/7/estado
```

### Datos que solicita

Para desactivar:

```json
{
  "estado": false
}
```

Para activar:

```json
{
  "estado": true
}
```

`estado` es obligatorio y debe enviarse como booleano JSON. Enviar `{}` o `{"estado": null}` devuelve `400`. Enviar únicamente este campo.

La operación conserva nombre y descripción. Asigna el estado solicitado; no invierte el estado automáticamente. Volver a enviar el estado actual también devuelve el servicio con ese estado.

### Qué devuelve

`200 OK` con el servicio actualizado. Ejemplo de desactivación:

```json
{
  "idServicio": 7,
  "nombre": "Transporte privado",
  "descripcion": "Traslado de viajeros en vehículo privado",
  "estado": false
}
```

### Errores

- `400`: falta el estado, es `null` o el cuerpo no tiene un formato válido.
- `404`: servicio inexistente.
- También aplican los errores comunes y la limitación sobre IDs no positivos.

## Errores comunes y manejo en la interfaz

| HTTP | Qué significa | Acción del frontend |
|---|---|---|
| `400` | Datos, parámetros o JSON inválidos. | Conservar el formulario y mostrar los errores por campo cuando existan. |
| `401` | No existe autenticación válida. | Reutilizar el flujo actual de renovación o inicio de sesión. |
| `403` | La cuenta no tiene permiso. | Mostrar acceso denegado. No repetir indefinidamente la solicitud. |
| `404` | Servicio inexistente. | Informar que el registro ya no está disponible y actualizar el listado. |
| `409` | Conflicto por nombre duplicado. | Conservar el formulario e indicar el conflicto de nombre en las operaciones de creación o edición. |
| `500` | Error interno o fallo conocido de validación. | Mostrar un aviso de error y permitir reintentar cuando corresponda. |

El formato común del proyecto es `ApiErrorResponse`. Ejemplo de validación:

```json
{
  "status": 400,
  "codigo": "ERROR_VALIDACION",
  "mensaje": "Los datos de la solicitud no son válidos.",
  "timestamp": "2026-11-26T20:00:00",
  "errores": {
    "nombre": "El nombre del servicio es obligatorio."
  }
}
```

`timestamp` es ilustrativo. `errores` contiene mensajes por campo y puede estar vacío. Utilizar el estado HTTP y, cuando exista, `codigo` para decidir el tratamiento; no depender de que `mensaje` tenga un texto exacto.

En las comprobaciones de la versión actual, el handler global respondió los errores y devolvió mensajes generales para `404` y `409`. No asumir que siempre se recibirá literalmente `Servicio no encontrado.` o `Ya existe un servicio con ese nombre.`.

### Limitaciones actuales del backend

1. **IDs no positivos:** se comprobó que `GET /api/admin/servicios/0` y `GET /api/admin/servicios/-1` responden `500`, aunque deben rechazarse como `400`. El frontend debe usar IDs positivos obtenidos de la API; el backend necesita corregir este manejo. `PUT` y `PATCH` utilizan la misma configuración de validación, por lo que ese escenario debe verificarse al corregirla.
2. **Dos handlers de errores:** coexisten el global y `ServicioExceptionHandler`. El segundo define `{ status, error, mensaje }`, sin `codigo`, `timestamp` ni `errores`. En la ejecución revisada respondió primero el global. Hasta unificar el backend, mostrar un mensaje general si faltan los campos opcionales; no crear una dependencia del formato particular del handler nuevo.
3. **Listado completo:** la API todavía no pagina. Cualquier paginación visual con este contrato se realiza sobre el arreglo recibido; no representa una paginación del servidor.

## Tipos de referencia para Angular

```typescript
export interface ServicioResponse {
  idServicio: number;
  nombre: string;
  descripcion: string | null;
  estado: boolean;
}

export interface ServicioRequest {
  nombre: string;
  descripcion?: string | null;
}

export interface ServicioEstadoRequest {
  estado: boolean;
}

export interface ServicioFiltros {
  nombre?: string;
  estado?: boolean;
}
```

El listado es `ServicioResponse[]`. Las otras cuatro operaciones devuelven `ServicioResponse`.

Al construir los parámetros de búsqueda, comprobar `filtros.estado !== undefined`; comprobar solo `if (filtros.estado)` omitiría el filtro `false` e impediría buscar exclusivamente inactivos.

La integración debe seguir la arquitectura del frontend: página o componente → contrato del repositorio → implementación HTTP. Reutilizar HttpClient, el interceptor de autenticación y el servicio de alertas existentes. Evitar solicitudes HTTP directas desde los componentes.

## Adaptación de la pantalla actual

La pantalla de Servicios todavía utiliza datos mock y el modelo genérico `RegistroAdmin`. Hay diferencias que deben resolverse al integrar:

| Pantalla actual | API real | Adaptación |
|---|---|---|
| `id` como texto, por ejemplo `s1` | `idServicio` numérico | Usar el ID real en las solicitudes. |
| `estado` como `Activo` o `Inactivo` | `estado` booleano | Mostrar etiquetas a partir de `true` o `false`. |
| Descripción como texto | Descripción puede ser `null` | Mostrar un campo vacío si llega `null`. |
| Campos `precio`, `tipo` y `proveedorId` | No existen en este contrato | No enviarlos ni presentar su guardado como parte de esta API. |

El backend actual no relaciona servicios con proveedores ni administra tarifas. Para incorporar esos datos se necesita acordar y ampliar el contrato; la integración actual debe limitarse a nombre, descripción y estado.

Después de crear, editar o cambiar el estado, volver a consultar el listado con los filtros vigentes. Esto permite que un registro desaparezca correctamente si deja de cumplir el filtro, por ejemplo al desactivarlo mientras se muestran solo activos. Bloquear envíos duplicados mientras una operación esté pendiente y conservar el formulario si el servidor rechaza el guardado.

## Comprobaciones para aceptar la integración

1. Con una cuenta ADMIN, listar los servicios y representar correctamente una lista vacía.
2. Buscar por una parte del nombre, combinar filtros y consultar exclusivamente inactivos con `estado=false`.
3. Crear con nombre válido y descripción opcional; mostrar el ID y estado que devuelve el servidor.
4. Rechazar nombre vacío, nombre de más de 100 caracteres y descripción de más de 255.
5. Intentar crear un nombre repetido, incluyendo una variación de mayúsculas, y conservar el formulario ante `409`.
6. Consultar y editar un servicio; conservar o borrar la descripción según los datos enviados.
7. Activar y desactivar; comprobar la actualización del listado y de sus filtros.
8. Manejar `404` al consultar o modificar un ID inexistente, y `401` o `403` según la sesión.
9. Mostrar errores por campo cuando existan y un mensaje de respaldo si no llegan `codigo` o `errores`.

Las comprobaciones de backend realizadas para esta versión utilizaron H2 en memoria: crear, listar, editar, filtrar, activar, desactivar y rechazar duplicados funcionaron; también se comprobaron `401`, `403` y el fallo de IDs no positivos. La verificación contra MySQL y la ejecución de esta lista sobre la interfaz integrada quedan pendientes.

## Referencias del contrato

- [Controlador de Servicios](../src/main/java/com/visiontour/servicio/controller/ServicioController.java)
- [DTO de creación y edición](../src/main/java/com/visiontour/servicio/dto/ServicioRequest.java)
- [DTO de cambio de estado](../src/main/java/com/visiontour/servicio/dto/ServicioEstadoRequest.java)
- [DTO de respuesta](../src/main/java/com/visiontour/servicio/dto/ServicioResponse.java)
- [Reglas del servicio](../src/main/java/com/visiontour/servicio/service/ServicioServiceImpl.java)
- [Consulta de filtros](../src/main/java/com/visiontour/servicio/repository/ServicioRepository.java)
- [Formato global de errores](../src/main/java/com/visiontour/common/exception/ApiErrorResponse.java)
- [Seguridad](SEGURIDAD.md)
- [Arquitectura del frontend](../../VisionTour/docs/arquitectura-frontend.md)
