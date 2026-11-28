// Constantes y validador compartido para imágenes de paquetes y comprobantes (máx. 5 MiB, JPG/PNG/WEBP).
export const MAX_TAMANO_IMAGEN_BYTES = 5 * 1024 * 1024;
const EXTENSIONES_PERMITIDAS = ['.jpg', '.jpeg', '.png', '.webp'];
const TIPOS_MIME_PERMITIDOS = new Set(['image/jpeg', 'image/png', 'image/webp']);

/** Valida formato, tamaño y contenido no vacío de una imagen antes de enviarla al backend. */
export function validarArchivoImagen(archivo: File | null | undefined, etiqueta = 'la imagen'): string | null {
  if (!archivo) return `Selecciona ${etiqueta} en formato JPG, PNG o WEBP.`;
  if (archivo.size <= 0) return `El archivo de ${etiqueta} está vacío.`;
  if (archivo.size > MAX_TAMANO_IMAGEN_BYTES) return `El archivo de ${etiqueta} supera el límite máximo de 5 MiB.`;

  const nombre = archivo.name.toLowerCase();
  const extensionValida = EXTENSIONES_PERMITIDAS.some(ext => nombre.endsWith(ext));
  const mimeValido = !archivo.type || TIPOS_MIME_PERMITIDOS.has(archivo.type.toLowerCase());
  if (!extensionValida || !mimeValido) {
    return 'Solo se permiten archivos JPG, PNG o WEBP.';
  }
  return null;
}
