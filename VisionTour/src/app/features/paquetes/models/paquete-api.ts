// Contratos TypeScript compartidos para el módulo de Paquetes Turísticos (Sprint 2).

export type EstadoPaquete = 'BORRADOR' | 'PUBLICADO' | 'INACTIVO';

export type EstadoSalida = 'DISPONIBLE' | 'CANCELADA';

export interface PaqueteServicioRequest {
  proveedorServicioId: number;
}

export interface ItinerarioDiaRequest {
  numeroDia: number;
  descripcion: string;
}

export interface SalidaProgramadaRequest {
  fechaSalida: string;
  cuposTotales: number;
}

export interface CrearPaqueteRequest {
  nombre: string;
  subtitulo?: string | null;
  descripcion: string;
  destinoId: number;
  precio: number;
  duracionDias: number;
  servicios: PaqueteServicioRequest[];
  itinerario: ItinerarioDiaRequest[];
  salidas: SalidaProgramadaRequest[];
}

export interface CambiarEstadoPaqueteRequest {
  estado: EstadoPaquete;
}

export interface PaqueteFiltroRequest {
  buscar?: string;
  destinoId?: number;
  estado?: EstadoPaquete;
  page?: number;
  size?: number;
}

export interface PaquetePublicoFiltroRequest {
  buscar?: string;
  destinoId?: number;
  precioMin?: number;
  precioMax?: number;
  page?: number;
  size?: number;
}

export interface PaqueteResumenResponse {
  id: number;
  nombre: string;
  subtitulo: string | null;
  destino: string;
  precio: number;
  duracionDias: number;
  duracionNoches: number;
  imagenPrincipal: string;
  estado: EstadoPaquete;
}

export interface PaqueteServicioResponse {
  proveedorServicioId: number;
  servicioId: number;
  servicio: string;
  proveedorId: number;
  proveedor: string;
}

export interface ServicioIncluidoResponse {
  id: number;
  nombre: string;
}

export interface ItinerarioDiaResponse {
  numeroDia: number;
  descripcion: string;
}

export interface SalidaProgramadaResponse {
  id: number;
  fechaSalida: string;
  fechaRetorno: string;
  cuposTotales: number;
  cuposDisponibles: number;
  estado: EstadoSalida;
  permiteReservar: boolean;
}

export type ActualizarPaqueteRequest = Omit<CrearPaqueteRequest, 'destinoId' | 'salidas'>;

export interface PaqueteDetalleResponse {
  tieneReservas?: boolean;
  id: number;
  destinoId: number;
  destino: string;
  nombre: string;
  subtitulo: string | null;
  descripcion: string;
  precio: number;
  duracionDias: number;
  duracionNoches: number;
  imagenPrincipal: string;
  estado: EstadoPaquete;
  fechaCreacion: string;
  servicios: PaqueteServicioResponse[];
  itinerario: ItinerarioDiaResponse[];
  salidas: SalidaProgramadaResponse[];
}

export interface PaqueteDetallePublicoResponse {
  id: number;
  destino: string;
  nombre: string;
  subtitulo: string | null;
  descripcion: string;
  precio: number;
  duracionDias: number;
  duracionNoches: number;
  imagenPrincipal: string;
  estado: EstadoPaquete;
  servicios: ServicioIncluidoResponse[];
  itinerario: ItinerarioDiaResponse[];
  salidas: SalidaProgramadaResponse[];
}

export interface PaquetesPaginaResponse {
  content: PaqueteResumenResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface ProveedorServicioDisponibleResponse {
  proveedorServicioId: number;
  proveedorId: number;
  proveedor: string;
  servicioId: number;
  servicio: string;
}
