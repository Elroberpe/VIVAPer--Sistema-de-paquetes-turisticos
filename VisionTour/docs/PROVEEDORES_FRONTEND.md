# API de proveedores para el frontend

[Índice de documentación](../README.md)

El módulo permite administrar el directorio de proveedores de la agencia y asociarles servicios del catálogo existente. Incluye registro, listado paginado, búsqueda por nombre, consulta de detalle, edición y activación o desactivación. Todas las operaciones requieren una cuenta activa con rol `ADMIN`.

Esta guía describe el contrato implementado en el backend. Los datos e identificadores de los ejemplos son ilustrativos: utiliza los IDs que devuelva tu entorno.

## Conexión y autenticación

La URL base local es `http://localhost:8085`. El puerto puede cambiar mediante `SERVER_PORT`. La ruta base del módulo es `/api/admin/proveedores`.

Envía el access token de la sesión en todas las solicitudes:

```http
Authorization: Bearer <accessToken>
Accept: application/json
```

En `POST`, `PUT` y `PATCH`, agrega `Content-Type: application/json`. Las rutas de proveedores se autentican mediante el JWT; no requieren el encabezado CSRF. El login y la renovación de sesión tienen su propio flujo de cookies y CSRF, explicado en [Autenticación](AUTENTICACION.md).

Sin token válido se devuelve `401`. Los roles `CLIENTE` y `EMPLEADO` reciben `403`. Oculta o protege la pantalla administrativa en el frontend, aunque el backend también comprueba los permisos.

Para conectar Angular desde otro origen, el backend debe tener ese origen en `CORS_ALLOWED_ORIGINS`, por ejemplo `http://localhost:4200`. Reutiliza la configuración de URL y el interceptor de autenticación existentes.

## Resumen de endpoints

Todas las rutas de esta tabla son relativas a `/api/admin/proveedores`.

| Método | Ruta | Qué hace | Respuesta exitosa |
|---|---|---|---|
| `GET` | Ruta base | Lista proveedores con filtros y paginación. | `200`, objeto con `content` y totales. |
| `GET` | `/{id}` | Obtiene los datos completos de un proveedor y sus servicios. | `200`, proveedor completo. |
| `POST` | Ruta base | Registra un proveedor activo. | `201`, proveedor completo y encabezado `Location`. |
| `PUT` | `/{id}` | Reemplaza los datos editables y la selección de servicios. | `200`, proveedor completo actualizado. |
| `PATCH` | `/{id}/estado` | Activa o desactiva un proveedor. | `200`, solo `idProveedor` y `estado`. |

`id` es un entero positivo. Un proveedor inexistente devuelve `404`. El módulo no expone un endpoint `DELETE`: para desactivarlo se utiliza `PATCH`.

## Datos para crear y editar

`POST` y `PUT` reciben el mismo objeto JSON:

```json
{
  "ruc": "20123456789",
  "nombre": "Hotel Andino",
  "encargado": "Ana Pérez",
  "email": "contacto@example.com",
  "telefono": "+51 987654321",
  "serviciosIds": [1, 2]
}
```

| Campo | Tipo JSON | Obligatorio | Validación y comportamiento |
|---|---|---|---|
| `ruc` | `string` | Sí | Exactamente 11 dígitos del `0` al `9`. Único entre todos los proveedores, incluidos los inactivos. |
| `nombre` | `string` | Sí | No puede quedar vacío. Máximo 150 caracteres. |
| `encargado` | `string` | Sí | No puede quedar vacío. Máximo 150 caracteres. |
| `email` | `string` o `null` | No | Formato de correo válido si se informa. Máximo 150 caracteres. |
| `telefono` | `string` | Sí | No puede quedar vacío. Máximo 20 caracteres. No hay una regla adicional de cantidad de dígitos en este módulo. |
| `serviciosIds` | `number[]` o `null` | No | IDs enteros positivos, existentes y sin repetidos. No admite elementos `null`. Omitido, `null` o `[]` significa una selección vacía. |

El servidor elimina espacios exteriores de `nombre`, `encargado`, `email` y `telefono`. Un correo vacío o con solo espacios se guarda como `null`. El RUC no se recorta: envíalo sin espacios y como texto. Su validación comprueba formato y unicidad; no consulta SUNAT.

No envíes `idProveedor`, `estado` ni objetos `servicios` dentro de este formulario. El servidor genera el ID, crea el proveedor activo y modifica su estado únicamente mediante el endpoint específico. Para asociar servicios se envían sus IDs en `serviciosIds`.

## Registrar un proveedor

```http
POST /api/admin/proveedores
Authorization: Bearer <accessToken>
Content-Type: application/json
```

Envía el JSON de la sección anterior. Puedes registrar un proveedor sin correo ni servicios:

```json
{
  "ruc": "20987654321",
  "nombre": "Transporte Costa",
  "encargado": "Luis Díaz",
  "telefono": "987654321"
}
```

Devuelve `201 Created` con un proveedor completo. Para el primer ejemplo, la respuesta tendría esta estructura:

```json
{
  "idProveedor": 15,
  "ruc": "20123456789",
  "nombre": "Hotel Andino",
  "encargado": "Ana Pérez",
  "email": "contacto@example.com",
  "telefono": "+51 987654321",
  "estado": true,
  "servicios": [
    { "idServicio": 1, "nombre": "Alojamiento" },
    { "idServicio": 2, "nombre": "Transporte" }
  ]
}
```

El encabezado `Location` contiene una ruta como `/api/admin/proveedores/15`. Puedes tomar el ID directamente del JSON para abrir el detalle. El proveedor se crea con `estado: true`; sin asociaciones, la respuesta contiene `servicios: []`.

Errores de negocio: `409` si el RUC ya existe o se intenta agregar un servicio inactivo; `404` si un servicio seleccionado no existe; `400` si los campos o la lista de IDs son inválidos.

## Listar y buscar proveedores

```http
GET /api/admin/proveedores?nombre=hotel&estado=activo&page=0&size=10
Authorization: Bearer <accessToken>
```

No lleva cuerpo. Todos los parámetros son opcionales:

| Parámetro | Tipo | Predeterminado | Comportamiento |
|---|---|---|---|
| `nombre` | Texto, máximo 150 caracteres | Sin filtro | Busca una parte del nombre, sin distinguir mayúsculas. Elimina espacios exteriores; vacío o con solo espacios no filtra. |
| `estado` | `activo` o `inactivo` | Ambos estados | `activo` filtra `true`; `inactivo` filtra `false`. Para mostrar todos, omite el parámetro. |
| `page` | Entero mayor o igual a `0` | `0` | Índice de página, comenzando en cero. |
| `size` | Entero de `1` a `100` | `10` | Número máximo de elementos por página. |

El filtro `estado` admite espacios exteriores y mayúsculas, pero conviene enviar los valores exactos en minúscula. `estado=true`, `estado=false`, `estado=todos` y `estado=` no son válidos y devuelven `400`.

Los filtros se combinan. La búsqueda se aplica únicamente a `nombre`, no a RUC, correo ni encargado. Los caracteres `%`, `_` y `!` se tratan como texto literal. El orden es por nombre ascendente y, en caso de empate, por ID ascendente; no hay parámetro de ordenación configurable.

Respuesta `200 OK`:

```json
{
  "content": [
    {
      "idProveedor": 15,
      "nombre": "Hotel Andino",
      "encargado": "Ana Pérez",
      "email": "contacto@example.com",
      "telefono": "+51 987654321",
      "estado": true
    }
  ],
  "page": 0,
  "size": 10,
  "totalElements": 1,
  "totalPages": 1
}
```

`content` contiene un resumen: **no incluye `ruc` ni `servicios`**. Para llenar el formulario de edición o mostrar esos datos, consulta el detalle por ID.

`totalElements` cuenta todos los proveedores que cumplen los filtros, no solo los de la página actual. `totalPages` indica cuántas páginas hay con el tamaño solicitado. Sin coincidencias, devuelve `content: []`, `totalElements: 0` y `totalPages: 0`. Una página ordinaria posterior a la última devuelve `content: []` y conserva los totales de la búsqueda.

En la interfaz, muestra la página como `page + 1`, vuelve a `page=0` al cambiar filtros o tamaño y utiliza `totalPages` para habilitar la navegación. En la versión actual, un `page` extremadamente alto puede devolver `500` por exceder el rango de desplazamiento soportado; evita generar índices arbitrarios desde el paginador.

## Consultar el detalle

```http
GET /api/admin/proveedores/15
Authorization: Bearer <accessToken>
```

No lleva parámetros de consulta ni cuerpo. Devuelve `200 OK` con el mismo objeto completo mostrado en la respuesta de registro: `idProveedor`, `ruc`, `nombre`, `encargado`, `email`, `telefono`, `estado` y `servicios`.

La consulta permite obtener proveedores activos e inactivos. `servicios` contiene objetos con `idServicio` y `nombre`, ordenados por ID ascendente. También incluye asociaciones existentes con servicios que ahora están inactivos. Cada resumen de servicio carece de campo `estado`; para conocerlo consulta el catálogo descrito más adelante.

Si el proveedor no existe, devuelve `404` con el mensaje `El proveedor no existe.`.

## Editar un proveedor

```http
PUT /api/admin/proveedores/15
Authorization: Bearer <accessToken>
Content-Type: application/json
```

Ejemplo de solicitud completa:

```json
{
  "ruc": "20123456789",
  "nombre": "Hotel Andino Centro",
  "encargado": "Ana Pérez",
  "email": null,
  "telefono": "987654321",
  "serviciosIds": [2, 3]
}
```

Devuelve `200 OK` con el proveedor completo actualizado, usando la misma estructura de la respuesta de registro. Se pueden editar proveedores activos e inactivos. La edición conserva el estado actual y permite mantener el mismo RUC o cambiarlo por uno que no pertenezca a otro proveedor.

**`PUT` reemplaza los campos editables y la selección completa de servicios.** Si el proveedor tenía `[1, 2]` y envías `[2, 3]`, se quita la asociación con `1`, se mantiene `2` y se agrega `3`. Si omites `serviciosIds`, envías `null` o envías `[]`, se eliminan todas las asociaciones. Omitir `email` lo deja en `null`.

Para conservar las asociaciones al cambiar solo datos de contacto, carga el detalle y transforma la selección actual:

```typescript
const serviciosIds = detalle.servicios.map(servicio => servicio.idServicio);
```

Incluye ese arreglo junto con los demás campos obligatorios. No construyas el formulario únicamente con la fila de la tabla, porque el listado no contiene RUC ni servicios.

Los errores de negocio son los mismos que en registro, más `404` cuando el proveedor no existe. Una solicitud rechazada por estas validaciones no debe aplicarse en la interfaz como si hubiera sido guardada.

## Activar o desactivar

```http
PATCH /api/admin/proveedores/15/estado
Authorization: Bearer <accessToken>
Content-Type: application/json
```

Para desactivar:

```json
{ "estado": false }
```

Para activar:

```json
{ "estado": true }
```

`estado` es obligatorio y se envía como booleano JSON. Devuelve `200 OK` con una respuesta reducida:

```json
{
  "idProveedor": 15,
  "estado": false
}
```

La operación asigna el valor solicitado: no es un interruptor que invierta el estado automáticamente. Repetir `false` mantiene al proveedor inactivo. No borra al proveedor, no libera su RUC ni elimina sus asociaciones con servicios.

Un cuerpo `{}` o `estado: null` devuelve `400`; un ID inexistente devuelve `404`. Después del éxito, actualiza el estado de la fila o recarga el listado. Si hay un filtro de estado aplicado, la fila puede dejar de pertenecer a los resultados y deben recalcularse los totales.

## Cargar el catálogo de servicios

Los servicios se administran en otro módulo. Para ofrecer nuevas asociaciones en un selector, consulta:

```http
GET /api/admin/servicios?estado=true
Authorization: Bearer <accessToken>
```

Aquí `estado` usa `true` o `false`, a diferencia del filtro de proveedores que usa `activo` o `inactivo`. El catálogo requiere rol `ADMIN` y devuelve `200 OK` con un **arreglo sin paginación**:

```json
[
  {
    "idServicio": 1,
    "nombre": "Alojamiento",
    "descripcion": "Servicio de alojamiento",
    "estado": true
  }
]
```

Muestra el `nombre` como etiqueta y utiliza `idServicio` como valor. Al guardar un proveedor, envía únicamente el arreglo de IDs en `serviciosIds`; no crees copias del catálogo ni envíes objetos completos de servicio.

Para editar y distinguir servicios inactivos ya asociados, puedes consultar `GET /api/admin/servicios` sin filtro de estado y combinar el catálogo con el detalle del proveedor. Aplica estas reglas:

| Situación | Qué permite el backend | Qué debe cuidar el formulario |
|---|---|---|
| Servicio activo y existente | Se puede agregar a un proveedor. | Ofrecerlo como nueva selección. |
| Servicio inactivo ya asociado | Se puede conservar o retirar al editar. | Mantenerlo seleccionado al cargar; no descartarlo por filtrar solo activos. |
| Servicio inactivo no asociado | No se puede agregar; devuelve `409`. | No ofrecerlo como nueva selección. |
| Servicio inactivo retirado en un guardado anterior | No se puede volver a agregar mientras siga inactivo. | Informar esta consecuencia al retirarlo. |
| ID de servicio inexistente | Devuelve `404`. | Recargar el catálogo si cambió mientras se editaba. |

Si un servicio se desactiva después de cargar el formulario, el guardado puede responder `409`. Conserva lo escrito, informa el conflicto y actualiza las opciones.

## Errores y mensajes para la pantalla

Los errores de proveedores utilizan esta estructura común:

```json
{
  "status": 409,
  "codigo": "CONFLICTO_DATOS",
  "mensaje": "Ya existe un proveedor con ese RUC.",
  "timestamp": "2026-11-26T10:30:00",
  "errores": {}
}
```

Ejemplo de validación de RUC:

```json
{
  "status": 400,
  "codigo": "ERROR_VALIDACION",
  "mensaje": "Los datos de la solicitud no son válidos.",
  "timestamp": "2026-11-26T10:30:00",
  "errores": {
    "ruc": "El RUC debe contener exactamente 11 dígitos."
  }
}
```

| HTTP | `codigo` habitual | Cuándo ocurre | Tratamiento en el frontend |
|---|---|---|---|
| `400` | `ERROR_VALIDACION` | Campos obligatorios, longitudes, formato de RUC o correo, IDs o paginación inválidos. | Mostrar los errores junto a los campos y un mensaje general. |
| `400` | `SOLICITUD_INVALIDA` | Estado de filtro no admitido o lista de servicios repetidos. | Mostrar `mensaje` y conservar los datos del formulario. |
| `400` | `JSON_INVALIDO` | JSON mal formado o valores incompatibles con el cuerpo esperado. | Revisar la construcción de la solicitud. |
| `401` | `NO_AUTENTICADO` | Token ausente, vencido o inválido, o sesión ya no válida. | Aplicar el flujo de renovación o login existente. |
| `403` | `ACCESO_DENEGADO` | La cuenta no tiene rol ADMIN; también puede deberse a CORS. | Mostrar falta de acceso; revisar el origen si falla desde el navegador. |
| `404` | `RECURSO_NO_ENCONTRADO` | El proveedor o alguno de los servicios no existe. | Mostrar `mensaje` y actualizar la información correspondiente. |
| `409` | `CONFLICTO_DATOS` | RUC duplicado o intento de agregar un servicio inactivo. | Mostrar el conflicto sin cerrar el formulario ni perder los cambios. |
| `415` | `TIPO_CONTENIDO_NO_SOPORTADO` | El cuerpo no se envía con un tipo de contenido compatible. | Enviar JSON con `Content-Type: application/json`. |
| `500` | `ERROR_INTERNO` | Fallo interno. | Mostrar el mensaje general y permitir reintentar. |

`errores` es un mapa de nombres de campo a mensajes. Puede estar vacío en errores de negocio; los errores de elementos de una lista pueden tener claves como `serviciosIds[0]`. Usa el código HTTP y `codigo` para decidir el comportamiento y `mensaje` para informar al usuario. Evita depender de una comparación exacta del texto de los mensajes.

## Tipos TypeScript de referencia

Estos tipos representan el contrato HTTP. Adáptalos a la organización del frontend existente.

```typescript
export interface ProveedorRequest {
  ruc: string;
  nombre: string;
  encargado: string;
  email?: string | null;
  telefono: string;
  serviciosIds?: number[] | null;
}

export interface ProveedorListaResponse {
  idProveedor: number;
  nombre: string;
  encargado: string;
  email: string | null;
  telefono: string;
  estado: boolean;
}

export interface ProveedorResponse extends ProveedorListaResponse {
  ruc: string;
  servicios: Array<{ idServicio: number; nombre: string }>;
}

export interface ProveedoresPaginaResponse {
  content: ProveedorListaResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface EstadoProveedorResponse {
  idProveedor: number;
  estado: boolean;
}

export interface ProveedorFiltros {
  nombre?: string;
  estado?: 'activo' | 'inactivo';
  page?: number;
  size?: number;
}

export interface ApiErrorResponse {
  status: number;
  codigo: string;
  mensaje: string;
  timestamp: string;
  errores: Record<string, string>;
}
```

En el selector de estado del listado, representa la opción «Todos» omitiendo el parámetro `estado`. Envía los filtros mediante parámetros HTTP codificados, no concatenando directamente el texto que escribió el usuario en la URL.

## Flujo de implementación de la pantalla

1. Verifica la sesión ADMIN y carga el listado con `page=0` y el tamaño elegido. Renderiza `content` y los totales.
2. Conecta la búsqueda por nombre y el filtro de estado; al cambiarlos vuelve a la primera página.
3. Para crear, carga servicios activos, valida el formulario y envía `POST`. Después de `201`, cierra el formulario y recarga los resultados.
4. Para editar, consulta primero `GET /{id}`, carga el catálogo y conserva las asociaciones inactivas existentes. Envía todos los datos editables y la selección completa mediante `PUT`.
5. Para activar o desactivar, utiliza `PATCH /{id}/estado` con el valor objetivo y actualiza la tabla después de recibir `200`.
6. Durante un guardado, deshabilita el envío duplicado. Si hay un error, conserva los datos y muestra el mensaje correspondiente.

## Comprobaciones de integración

| Caso | Resultado esperado |
|---|---|
| Abrir el módulo sin sesión o con CLIENTE o EMPLEADO | La API rechaza con `401` o `403`, respectivamente. |
| Registrar un proveedor válido sin servicios ni correo | `201`, `estado: true`, `email: null` y `servicios: []`. |
| Registrar o editar con RUC duplicado | `409`, sin presentar el formulario como guardado. |
| Enviar RUC de longitud incorrecta, correo inválido o campos obligatorios vacíos | `400` y errores de validación. |
| Buscar por nombre y combinar el estado | Solo aparecen coincidencias; los totales corresponden a los filtros. |
| Navegar y cambiar filtros o tamaño | Se usa paginación desde cero y se reinicia la página cuando corresponde. |
| Editar datos de contacto conservando servicios | Se mantienen todas las asociaciones incluidas en `serviciosIds`. |
| Editar con `serviciosIds: []` | Se quitan todas las asociaciones. |
| Conservar un servicio asociado que pasó a inactivo | Se guarda correctamente sin descartar la asociación. |
| Intentar agregar un servicio inactivo o inexistente | `409` o `404`, respectivamente. |
| Desactivar y volver a activar | Cambia el estado sin perder datos ni servicios. |

Para ejecutar las pruebas del módulo desde la raíz del backend:

```powershell
.\mvnw.cmd "-Dtest=ProveedorIntegrationTests,ProveedorServiceTests" test
```

Estas pruebas de integración utilizan H2 con el perfil `test`. La comprobación contra MySQL y la prueba de la pantalla conectada deben realizarse en los entornos de pruebas correspondientes.

## Código que define el contrato

- [Controlador y rutas](../src/main/java/com/visiontour/proveedor/controller/ProveedorController.java).
- [Campos y validaciones de entrada](../src/main/java/com/visiontour/proveedor/dto/ProveedorRequest.java).
- [Respuesta completa](../src/main/java/com/visiontour/proveedor/dto/ProveedorResponse.java) y [respuesta del listado](../src/main/java/com/visiontour/proveedor/dto/ProveedoresPaginaResponse.java).
- [Reglas de negocio y filtros](../src/main/java/com/visiontour/proveedor/service/ProveedorServiceImpl.java).
- [Catálogo de servicios](../src/main/java/com/visiontour/servicio/controller/ServicioController.java).
- [Errores HTTP](../src/main/java/com/visiontour/common/exception/GlobalExceptionHandler.java).
- [Pruebas de integración de proveedores](../src/test/java/com/visiontour/proveedor/ProveedorIntegrationTests.java).
