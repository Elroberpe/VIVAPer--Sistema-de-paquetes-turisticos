import { HttpErrorResponse } from '@angular/common/http';

// Estructura estándar de error que devuelve GlobalExceptionHandler en el backend.
export interface ApiErrorResponse {
  status?: number;
  codigo?: string | null;
  mensaje?: string | null;
  timestamp?: string;
  errores?: Record<string, string> | null;
}

/** Extrae el cuerpo tipado de un HttpErrorResponse si viene en formato ApiErrorResponse. */
export function extraerApiError(error: unknown): ApiErrorResponse | null {
  if (!(error instanceof HttpErrorResponse) || !error.error || typeof error.error !== 'object') {
    return null;
  }
  return error.error as ApiErrorResponse;
}

/** Obtiene el código de negocio de la API (por ejemplo PRECIO_CAMBIADO o CUPOS_INSUFICIENTES). */
export function extraerCodigoError(error: unknown): string | null {
  const cuerpo = extraerApiError(error);
  return typeof cuerpo?.codigo === 'string' && cuerpo.codigo.trim() ? cuerpo.codigo.trim() : null;
}

/** Extrae el mapa campo -> mensaje cuando el backend responde 400 con errores de validación. */
export function extraerErroresCampos(error: unknown): Record<string, string> {
  if (!(error instanceof HttpErrorResponse) || error.status !== 400) return {};
  const errores = extraerApiError(error)?.errores;
  if (!errores || typeof errores !== 'object') return {};
  const limpio: Record<string, string> = {};
  for (const [clave, valor] of Object.entries(errores)) {
    if (typeof valor === 'string' && valor.trim()) limpio[clave] = valor;
  }
  return limpio;
}

/** Traduce errores HTTP comunes a mensajes claros para el usuario sin exponer detalles internos. */
export function mensajeErrorApi(error: unknown, defecto = 'No pudimos completar la operación. Inténtalo de nuevo.'): string {
  if (!(error instanceof HttpErrorResponse)) return defecto;
  const mensajeApi = extraerApiError(error)?.mensaje;
  const textoApi = typeof mensajeApi === 'string' && mensajeApi.trim() ? mensajeApi.trim() : '';

  switch (error.status) {
    case 0:
      return 'No se pudo conectar con el servidor. Verifica tu conexión e inténtalo de nuevo.';
    case 401:
      return 'Tu sesión terminó. Vuelve a iniciar sesión para continuar.';
    case 403:
      return textoApi || 'No tienes permiso para realizar esta acción.';
    case 404:
      return textoApi || 'El recurso solicitado ya no está disponible.';
    case 413:
      return textoApi || 'El archivo supera el tamaño máximo permitido de 5 MiB.';
    case 415:
      return textoApi || 'Formato de archivo no admitido. Usa JPG, PNG o WEBP.';
    case 400:
    case 409:
      return textoApi || (error.status === 400 ? 'Revisa los datos ingresados.' : 'La operación entró en conflicto con el estado actual.');
    default:
      return defecto;
  }
}
