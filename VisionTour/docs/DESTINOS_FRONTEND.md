# API de destinos para el frontend

[Índice](../README.md)

El módulo permite consultar el catálogo público de destinos activos y administrar destinos desde una cuenta con rol `ADMIN`. Esta guía describe las siete operaciones implementadas, los datos que solicita y devuelve cada una, y cómo consumirlas desde Angular.

## Conexión y permisos

URL base local por defecto: `http://localhost:8085`. El puerto puede cambiar con `SERVER_PORT`; configura la URL base en el entorno del frontend.

| Uso | Ruta base | Autenticación |
|---|---|---|
| Catálogo público | `/api/public/destinos` | No requiere iniciar sesión. |
| Administración | `/api/admin/destinos` | JWT válido de una cuenta activa con rol `ADMIN`. |

En las operaciones administrativas envía:

```http
Authorization: Bearer <accessToken>
Accept: application/json
```

En `POST`, `PUT` y `PATCH` agrega `Content-Type: application/json`. El JWT se obtiene en el login, en el campo `accessToken`; consulta [Autenticación](AUTENTICACION.md). La cookie de renovación por sí sola no autentica las operaciones de destinos.

Las rutas de destinos no requieren token CSRF. Las operaciones `POST /api/auth/**` sí lo requieren. El navegador debe usar un origen autorizado mediante `CORS_ALLOWED_ORIGINS`, por ejemplo `http://localhost:4200`; consulta [Seguridad](SEGURIDAD.md).

En las consultas públicas conviene omitir `Authorization`: si se envía un JWT inválido o vencido, la validación de seguridad puede rechazar la solicitud con `401` aunque la ruta sea pública.

## Resumen de endpoints

Todas las rutas de esta tabla son relativas a la URL base. `{id}` es el valor de `idDestino` recibido del servidor.

| Método | Endpoint | Qué hace | Qué solicita | Respuesta exitosa |
|---|---|---|---|---|
| `GET` | `/api/public/destinos` | Lista solo destinos activos. | Sin cuerpo ni filtros implementados. | `200`, arreglo de destinos. |
| `GET` | `/api/public/destinos/{id}` | Consulta un destino activo. | ID en la ruta. | `200`, un destino. |
| `GET` | `/api/admin/destinos` | Lista activos e inactivos, con filtros opcionales. | Query params `nombre` y `estado`. | `200`, arreglo de destinos. |
| `GET` | `/api/admin/destinos/{id}` | Consulta un destino, cualquiera sea su estado. | ID en la ruta. | `200`, un destino. |
| `POST` | `/api/admin/destinos` | Crea un destino activo. | JSON `DestinoRequest`. | `201`, destino creado. |
| `PUT` | `/api/admin/destinos/{id}` | Actualiza los datos de un destino. | ID y JSON `DestinoRequest`. | `200`, destino actualizado. |
| `PATCH` | `/api/admin/destinos/{id}/estado` | Activa o desactiva un destino. | ID y JSON con `estado`. | `200`, destino actualizado. |

Los listados devuelven un arreglo directo, ordenado por `idDestino` ascendente. No hay paginación ni parámetros de ordenamiento. Si no hay resultados, devuelven `[]` con `200`.

## Datos que devuelve un destino

Todos los endpoints usan los mismos campos de `DestinoResponse`. Las operaciones sobre un destino devuelven un objeto directo, sin envoltorios `data` o `content`.

```json
{
  "idDestino": 1,
  "nombre": "Cusco",
  "ubicacion": "Cusco, Perú",
  "subtitulo": "Historia y cultura en los Andes",
  "descripcion": "Conoce los atractivos culturales y naturales de Cusco.",
  "imagenUrl": "https://example.com/imagenes/cusco.jpg",
  "estado": true
}
```

Los IDs y las URLs de los ejemplos son ilustrativos. Usa los valores devueltos por tu entorno.

| Campo | Tipo JSON | Significado |
|---|---|---|
| `idDestino` | `number` entero | Identificador generado por el backend. No se llama `id`. |
| `nombre` | `string` | Nombre del destino. |
| `ubicacion` | `string` | Ubicación en texto libre. |
| `subtitulo` | `string` | Texto breve del destino. |
| `descripcion` | `string` | Descripción del destino. |
| `imagenUrl` | `string` o `null` | Dirección de la imagen, si se registró. |
| `estado` | `boolean` | `true`: activo; `false`: inactivo. |

## Datos para crear y editar

`POST` y `PUT` reciben el mismo JSON `DestinoRequest`:

```json
{
  "nombre": "Cusco",
  "ubicacion": "Cusco, Perú",
  "subtitulo": "Historia y cultura en los Andes",
  "descripcion": "Conoce los atractivos culturales y naturales de Cusco.",
  "imagenUrl": "https://example.com/imagenes/cusco.jpg"
}
```

| Campo | Obligatorio | Validación del backend |
|---|---|---|
| `nombre` | Sí | No admite `null`, vacío ni solo espacios. Máximo 100 caracteres. |
| `ubicacion` | Sí | No admite `null`, vacío ni solo espacios. Máximo 150 caracteres. |
| `subtitulo` | Sí | No admite `null`, vacío ni solo espacios. Máximo 100 caracteres. |
| `descripcion` | Sí | No admite `null`, vacío ni solo espacios. Sin máximo explícito en el DTO. |
| `imagenUrl` | No | Máximo 500 caracteres. Se puede omitir o enviar `null`. |

No envíes `idDestino` ni `estado` en este JSON: no forman parte del DTO de creación y edición. El estado se administra mediante su endpoint específico.

Reglas que afectan al formulario:

- El backend elimina espacios exteriores de los campos antes de guardarlos. Las validaciones de tamaño se realizan antes de esa normalización.
- Una imagen omitida, `null`, vacía o con solo espacios se guarda como `null`.
- `imagenUrl` recibe texto. No hay carga de archivos ni endpoint de subida de imágenes en este módulo. El DTO comprueba su longitud, pero no valida el formato de URL.
- La combinación de `nombre` y `ubicacion` debe ser única. La comprobación del servicio elimina espacios exteriores e ignora mayúsculas y minúsculas. También considera los destinos inactivos.
- En la edición se permite conservar el nombre y la ubicación del propio destino; el conflicto se comprueba contra otros registros.

## Consultas públicas

### Listar destinos activos

```http
GET /api/public/destinos
```

No solicita cuerpo ni autenticación. Devuelve `200 OK` con un arreglo de `DestinoResponse`, siempre con `estado: true`.

```json
[
  {
    "idDestino": 1,
    "nombre": "Cusco",
    "ubicacion": "Cusco, Perú",
    "subtitulo": "Historia y cultura en los Andes",
    "descripcion": "Conoce los atractivos culturales y naturales de Cusco.",
    "imagenUrl": null,
    "estado": true
  }
]
```

Este endpoint no declara filtros. Enviar `nombre` o `estado=false` no permite buscar ni consultar inactivos a través del catálogo público.

### Consultar el detalle público

```http
GET /api/public/destinos/1
```

Solicita únicamente el ID en la ruta. Devuelve `200 OK` con el objeto completo de la sección de respuesta. Si el destino no existe o está inactivo, devuelve `404 RECURSO_NO_ENCONTRADO`.

## Administración de destinos

Todas las operaciones de esta sección requieren `Authorization: Bearer <accessToken de ADMIN>`. Sin autenticación válida devuelven `401`; una cuenta `CLIENTE` o `EMPLEADO` recibe `403`.

### Listar y filtrar

```http
GET /api/admin/destinos?nombre=cus&estado=true
Authorization: Bearer <accessToken de ADMIN>
```

| Query param | Tipo | Comportamiento |
|---|---|---|
| `nombre` | `string`, opcional | Busca coincidencias parciales en el nombre, ignorando mayúsculas y minúsculas. Elimina espacios exteriores. Omitido, vacío o con solo espacios no filtra por nombre. |
| `estado` | `boolean`, opcional | `true`: activos; `false`: inactivos. Omitido: ambos estados. |

Los filtros se combinan. No hay filtro por ubicación. Ejemplos:

```http
GET /api/admin/destinos
GET /api/admin/destinos?nombre=cus
GET /api/admin/destinos?estado=false
GET /api/admin/destinos?nombre=cus&estado=true
```

Devuelve `200 OK` con un arreglo de `DestinoResponse`. Envía los booleanos como `true` o `false` y codifica los parámetros con `HttpParams` o una herramienta equivalente. Un valor incompatible, como `estado=abc`, devuelve `400 SOLICITUD_INVALIDA`.

### Consultar el detalle administrativo

```http
GET /api/admin/destinos/1
Authorization: Bearer <accessToken de ADMIN>
```

No lleva cuerpo. Devuelve `200 OK` con un `DestinoResponse`, incluso si `estado` es `false`. Si el ID no existe, devuelve `404 RECURSO_NO_ENCONTRADO`.

### Crear un destino

```http
POST /api/admin/destinos
Authorization: Bearer <accessToken de ADMIN>
Content-Type: application/json
```

Envía el JSON de la sección de creación y edición. Devuelve `201 Created` con el objeto completo creado, su nuevo `idDestino` y `estado: true`. El servidor decide el estado inicial.

Los campos inválidos devuelven `400 ERROR_VALIDACION`; un nombre y ubicación duplicados devuelven `409 CONFLICTO_DATOS`.

### Editar un destino

```http
PUT /api/admin/destinos/1
Authorization: Bearer <accessToken de ADMIN>
Content-Type: application/json
```

Envía el JSON completo de creación y edición. Los cuatro textos obligatorios deben estar presentes; no es una edición parcial. Para quitar la imagen, envía `"imagenUrl": null`. Omitir `imagenUrl` también borra su valor anterior.

Devuelve `200 OK` con el objeto completo actualizado. Conserva el ID y el estado anterior; permite editar destinos inactivos. Puede devolver `400` por validación, `404` si no existe o `409` por duplicidad.

### Activar o desactivar

```http
PATCH /api/admin/destinos/1/estado
Authorization: Bearer <accessToken de ADMIN>
Content-Type: application/json
```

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

`estado` es obligatorio y debe enviarse como booleano JSON. Omitirlo o enviarlo como `null` devuelve `400 ERROR_VALIDACION`, con `errores.estado: "El estado es obligatorio"`.

Devuelve `200 OK` con el destino completo y su estado actualizado. No alterna automáticamente el valor: establece exactamente el estado enviado. Si ya tenía ese estado, lo conserva. Si el ID no existe, devuelve `404`.

Al desactivar, el registro sigue disponible para el administrador, desaparece del listado público y su detalle público devuelve `404`. Al activarlo vuelve a estar disponible públicamente. No hay endpoint `DELETE` en este módulo.

## Errores y validaciones

Los errores usan el formato común `ApiErrorResponse`:

```json
{
  "status": 400,
  "codigo": "ERROR_VALIDACION",
  "mensaje": "Los datos de la solicitud no son válidos.",
  "timestamp": "2026-11-26T10:30:00",
  "errores": {
    "nombre": "El nombre es obligatorio"
  }
}
```

`timestamp` es una fecha y hora en texto sin zona horaria explícita. `errores` relaciona el nombre de cada campo con su mensaje; fuera de la validación normalmente es `{}`. Si un campo tiene varias infracciones, sus mensajes pueden aparecer unidos por `; `.

| HTTP | `codigo` | Cuándo ocurre | Acción del frontend |
|---|---|---|---|
| `400` | `ERROR_VALIDACION` | Faltan campos obligatorios o se superan las longitudes. | Asociar `errores` a los controles del formulario. |
| `400` | `JSON_INVALIDO` | JSON mal formado, cuerpo requerido ausente o datos que no se pueden convertir. | Revisar el cuerpo y los tipos enviados. |
| `400` | `SOLICITUD_INVALIDA` | ID o filtro con un tipo incompatible, por ejemplo `/destinos/abc`. | Revisar la ruta y los parámetros. |
| `401` | `NO_AUTENTICADO` | Falta JWT en administración, es inválido o venció; también si la cuenta ya no es válida para el token. | Aplicar el flujo de renovación o login existente. |
| `403` | `ACCESO_DENEGADO` | Rol sin permiso o solicitud rechazada por CORS. | Revisar permisos; si el navegador bloquea la lectura, revisar CORS. |
| `404` | `RECURSO_NO_ENCONTRADO` | Destino inexistente; en el detalle público también un destino inactivo. | Mostrar que el destino no está disponible. |
| `409` | `CONFLICTO_DATOS` | Duplicidad de nombre y ubicación o conflicto de integridad. | Informar el conflicto y permitir corregir los datos. |
| `415` | `TIPO_CONTENIDO_NO_SOPORTADO` | Cuerpo enviado en un formato incompatible. | Enviar JSON con `Content-Type: application/json`. |
| `500` | `ERROR_INTERNO` | Fallo inesperado del servidor. | Mostrar un error general sin asumir que el formulario es inválido. |

Los mensajes de validación de campos son:

| Campo | Mensaje por obligatorio | Mensaje por longitud |
|---|---|---|
| `nombre` | `El nombre es obligatorio` | `El nombre no puede superar los 100 caracteres` |
| `ubicacion` | `La ubicación es obligatoria` | `La ubicación no puede superar los 150 caracteres` |
| `subtitulo` | `El subtítulo es obligatorio` | `El subtítulo no puede superar los 100 caracteres` |
| `descripcion` | `La descripción es obligatoria` | Sin validación de longitud en el DTO. |
| `imagenUrl` | Opcional. | `La URL de imagen no puede superar los 500 caracteres` |
| `estado` | `El estado es obligatorio` | No aplica. |

Para un destino no encontrado, el JSON usa `mensaje: "El recurso solicitado no existe."`. Para un conflicto usa `mensaje: "No se puede completar la operación por un conflicto con los datos existentes."`. El manejador global sustituye los motivos internos del servicio por estos mensajes; no esperes recibir literalmente `Destino no encontrado` ni `Ya existe un destino con ese nombre y ubicación`.

## Tipos y consumo desde Angular

Estos tipos reproducen los contratos JSON:

```typescript
export interface DestinoResponse {
  idDestino: number;
  nombre: string;
  ubicacion: string;
  subtitulo: string;
  descripcion: string;
  imagenUrl: string | null;
  estado: boolean;
}

export interface DestinoRequest {
  nombre: string;
  ubicacion: string;
  subtitulo: string;
  descripcion: string;
  imagenUrl?: string | null;
}

export interface DestinoEstadoRequest {
  estado: boolean;
}

export interface ApiErrorResponse {
  status: number;
  codigo: string;
  mensaje: string;
  timestamp: string;
  errores: Record<string, string>;
}
```

Ejemplo de servicio adaptable al entorno y a la autenticación del proyecto. Los tipos anteriores deben estar en el mismo archivo o importados. Se presupone que `HttpClient` ya está configurado en la aplicación.

```typescript
import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';

@Injectable({ providedIn: 'root' })
export class DestinosService {
  private readonly http = inject(HttpClient);
  // Sustituir por la URL configurada en el entorno del frontend.
  private readonly api = 'http://localhost:8085/api';

  listarPublicos() {
    return this.http.get<DestinoResponse[]>(`${this.api}/public/destinos`);
  }

  obtenerPublico(id: number) {
    return this.http.get<DestinoResponse>(`${this.api}/public/destinos/${id}`);
  }

  listarAdmin(token: string, nombre?: string, estado?: boolean) {
    let params = new HttpParams();
    if (nombre?.trim()) params = params.set('nombre', nombre.trim());
    // Comprobar undefined permite enviar también estado=false.
    if (estado !== undefined) params = params.set('estado', String(estado));
    return this.http.get<DestinoResponse[]>(`${this.api}/admin/destinos`, {
      headers: this.autorizacion(token), params
    });
  }

  obtenerAdmin(id: number, token: string) {
    return this.http.get<DestinoResponse>(`${this.api}/admin/destinos/${id}`, {
      headers: this.autorizacion(token)
    });
  }

  crear(body: DestinoRequest, token: string) {
    return this.http.post<DestinoResponse>(`${this.api}/admin/destinos`, body, {
      headers: this.autorizacion(token)
    });
  }

  actualizar(id: number, body: DestinoRequest, token: string) {
    return this.http.put<DestinoResponse>(`${this.api}/admin/destinos/${id}`, body, {
      headers: this.autorizacion(token)
    });
  }

  cambiarEstado(id: number, estado: boolean, token: string) {
    const body: DestinoEstadoRequest = { estado };
    return this.http.patch<DestinoResponse>(
      `${this.api}/admin/destinos/${id}/estado`, body,
      { headers: this.autorizacion(token) }
    );
  }

  private autorizacion(token: string) {
    return { Authorization: `Bearer ${token}` };
  }
}
```

Los métodos devuelven observables: el componente o consumidor debe suscribirse mediante el patrón que use el proyecto. Si ya existe un interceptor de autenticación, reutilízalo en las rutas administrativas y adapta el ejemplo para evitar pasar el token en cada método. Configúralo para omitir tokens vencidos en las rutas públicas.

Para el formulario de alta y edición, aplica las mismas reglas de obligatoriedad y longitud; una cadena de solo espacios debe considerarse inválida. Usa `idDestino` como clave de la tabla y para las rutas, representa `estado` como activo/inactivo y muestra una imagen de reemplazo cuando `imagenUrl` sea `null` o no cargue. Al guardar o cambiar el estado, utiliza el objeto devuelto o vuelve a consultar el listado para mantener los filtros actualizados.

## Pruebas de integración propuestas

Ejecutar en desarrollo con datos de prueba y un ID obtenido de la API:

| Caso | Resultado esperado |
|---|---|
| Consultar el listado público sin sesión. | `200`, solo activos o `[]`. |
| Crear con un ADMIN y datos válidos. | `201`, nuevo `idDestino`, `estado: true`. |
| Crear sin imagen y consultar el resultado. | `imagenUrl: null`. |
| Enviar un texto obligatorio vacío o solo con espacios. | `400 ERROR_VALIDACION` y error del campo. |
| Exceder los máximos de nombre, ubicación, subtítulo o imagen. | `400 ERROR_VALIDACION`. |
| Repetir nombre y ubicación, incluso cambiando mayúsculas o espacios exteriores. | `409 CONFLICTO_DATOS`. |
| Editar conservando el propio nombre y ubicación. | `200`, sin conflicto con el mismo registro. |
| Editar enviando todos los campos obligatorios e `imagenUrl: null`. | `200`, imagen eliminada del registro. |
| Desactivar mediante `PATCH`. | `200`, `estado: false`; desaparece del listado público y el detalle público da `404`. |
| Consultar el destino desactivado como ADMIN. | `200`, `estado: false`. |
| Filtrar administración con `estado=false`. | Solo inactivos. |
| Repetir la desactivación del mismo destino. | `200`, sigue inactivo. |
| Reactivar y consultar públicamente. | `200`, vuelve a estar disponible. |
| Enviar `{}` o `{"estado": null}` al cambio de estado. | `400 ERROR_VALIDACION`. |
| Consultar un ID inexistente. | `404 RECURSO_NO_ENCONTRADO`. |
| Administrar sin JWT o con JWT vencido. | `401 NO_AUTENTICADO`. |
| Administrar con rol CLIENTE o EMPLEADO. | `403 ACCESO_DENEGADO`. |

## Archivos que definen el contrato

- [DestinoPublicController](../src/main/java/com/visiontour/destino/controller/DestinoPublicController.java) y [DestinoController](../src/main/java/com/visiontour/destino/controller/DestinoController.java): rutas, métodos y estados de éxito.
- [DestinoRequest](../src/main/java/com/visiontour/destino/dto/DestinoRequest.java), [DestinoEstadoRequest](../src/main/java/com/visiontour/destino/dto/DestinoEstadoRequest.java) y [DestinoResponse](../src/main/java/com/visiontour/destino/dto/DestinoResponse.java): campos y validaciones.
- [DestinoServiceImpl](../src/main/java/com/visiontour/destino/service/DestinoServiceImpl.java) y [DestinoRepository](../src/main/java/com/visiontour/destino/repository/DestinoRepository.java): normalización, duplicidad, filtros y visibilidad pública.
- [SecurityConfig](../src/main/java/com/visiontour/config/SecurityConfig.java), [SecurityErrorHandler](../src/main/java/com/visiontour/security/SecurityErrorHandler.java) y [GlobalExceptionHandler](../src/main/java/com/visiontour/common/exception/GlobalExceptionHandler.java): permisos y formato de errores.
