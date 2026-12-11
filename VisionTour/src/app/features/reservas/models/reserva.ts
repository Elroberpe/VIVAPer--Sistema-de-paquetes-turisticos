// Contratos TypeScript compartidos para los módulos de Reservas y Pagos (Sprint 2).
import type { ItinerarioDiaResponse, ServicioIncluidoResponse } from '../../paquetes/models/paquete-api';

export type EstadoReserva =
  | 'PENDIENTE'
  | 'OBSERVADA'
  | 'CONFIRMADA'
  | 'VENCIDA'
  | 'CANCELADA';

export type AccionReserva =
  | 'RETENCION'
  | 'CONFIRMACION'
  | 'CANCELACION'
  | 'VENCIMIENTO'
  | 'DEVOLUCION';

export type EstadoDevolucion = 'PENDIENTE' | 'COMPLETADA';

export type ResultadoCierre =
  | 'SIN_ABONO'
  | 'CORRECCION_VENCIDA'
  | 'CON_DEVOLUCION'
  | 'SIN_DEVOLUCION';

export type MetodoPago = 'YAPE' | 'PLIN' | 'TRANSFERENCIA';

export type EstadoPago = 'EN_REVISION' | 'RECHAZADO' | 'APROBADO' | 'DEVUELTO';

export type EstadoComprobante = 'EN_REVISION' | 'RECHAZADO' | 'APROBADO';

export type DecisionResolucion = 'CONFIRMAR' | 'CANCELAR_SIN_ABONO';

export type CuentaReceptora = 'BCP_01' | 'INTERBANK_01';

export interface CrearReservaRequest {
  salidaId: number;
  cantidadPersonas: number;
  precioUnitarioConsultado: number;
  metodoPago: MetodoPago;
}

export interface RetenerReservaRequest {
  motivo: string;
}

export interface CancelarReservaRequest {
  motivo: string;
  // Obligatorio (> 0) solo en reservas retenidas con abono; omitir en confirmadas.
  montoDevolucion?: number | null;
}

export interface CancelacionReservaResponse {
  reservaId: number;
  estadoReserva: EstadoReserva;
  estadoPago: EstadoPago;
  resultadoCierre: ResultadoCierre;
  requiereDevolucion: boolean;
  porcentajeAplicado: number;
  montoDevuelto: number | null;
}

// Datos del formulario administrativo para completar una devolución pendiente (#8).
export interface CompletarDevolucionRequest {
  metodoDevolucion: MetodoPago;
  cuentaOrigen: CuentaReceptora;
  referenciaOperacion: string;
  destinoDevolucion?: string | null;
  observacion?: string | null;
}

// Resumen público de devolución expuesto al cliente solo cuando está COMPLETADA (#8b).
export interface DevolucionResumenResponse {
  id: number;
  estado: EstadoDevolucion;
  montoDevuelto: number;
  metodoDevolucion: MetodoPago | null;
  destinoDevolucion: string | null;
  fechaDevolucion: string | null;
  tieneComprobante: boolean;
}

// Detalle completo de devolución expuesto exclusivamente al administrador (#8).
export interface DevolucionAdminResponse {
  id: number;
  reservaId: number;
  pagoId: number;
  estado: EstadoDevolucion;
  montoDevuelto: number;
  fechaSolicitud: string;
  metodoDevolucion: MetodoPago | null;
  cuentaOrigen: CuentaReceptora | null;
  referenciaOperacion: string | null;
  destinoDevolucion: string | null;
  procesadoPor: number | null;
  fechaDevolucion: string | null;
  tieneComprobante: boolean;
}

export interface MovimientoVerificadoRequest {
  cuentaReceptora: CuentaReceptora;
  referenciaOperacion: string;
  importeVerificado: number;
}

export interface AprobarPagoRequest {
  numeroVersion: number;
  movimiento: MovimientoVerificadoRequest;
}

export interface ObservarPagoRequest {
  motivo: string;
  requiereRevisionManual: boolean;
  numeroVersion: number;
}

export interface ResolverPagoRequest {
  decision: DecisionResolucion;
  numeroVersion: number;
  motivo: string;
  movimiento?: MovimientoVerificadoRequest | null;
}

export interface ComprobanteHistorialResponse {
  numeroVersion: number;
  metodoPago: MetodoPago;
  estado: EstadoComprobante;
  fechaEnvio: string;
  revisadoPor: number | null;
  fechaRevision: string | null;
  motivoRechazo: string | null;
}

export interface MovimientoRegistradoResponse {
  cuentaReceptora: CuentaReceptora;
  referenciaOperacion: string;
}

export interface PagoHistorialResponse {
  versiones: ComprobanteHistorialResponse[];
  movimiento: MovimientoRegistradoResponse | null;
}

export interface PagoRevisionResponse {
  reservaId: number;
  estadoReserva: EstadoReserva;
  estadoPago: EstadoPago;
  metodoPago: MetodoPago;
  numeroVersion: number;
  fechaVencimientoCorreccion: string | null;
  reenvioUtilizado: boolean;
  requiereRevisionManual: boolean;
  permiteReenvio: boolean;
}

export interface ReservaDecisionResponse {
  accion: AccionReserva;
  actorId: number | null;
  motivo: string | null;
  fecha: string;
}

export interface DetalleAdministrativoResponse {
  clienteId: number;
  motivoRetencion: string | null;
  decisiones: ReservaDecisionResponse[];
  historialPago: PagoHistorialResponse;
  devolucionAdmin?: DevolucionAdminResponse | null;
}

export interface ReservaResumenResponse {
  id: number;
  paqueteNombre: string;
  paqueteImagen: string | null;
  destinoNombre: string | null;
  destinoUbicacion: string | null;
  fechaSalida: string;
  cantidadPersonas: number;
  precioTotal: number;
  estadoReserva: EstadoReserva;
  estadoPago: EstadoPago;
  fechaReserva: string;
  requiereRevisionManual: boolean;
  estadoDevolucion?: EstadoDevolucion | null;
}

export interface ReservaDetalleResponse {
  id: number;
  paqueteNombre: string;
  paqueteSubtitulo: string | null;
  duracionDias: number;
  duracionNoches: number;
  fechaRetorno: string;
  fechaEnvioComprobante: string;
  servicios: ServicioIncluidoResponse[];
  itinerario: ItinerarioDiaResponse[];
  paqueteImagen: string | null;
  destinoNombre: string | null;
  destinoUbicacion: string | null;
  fechaSalida: string;
  cantidadPersonas: number;
  precioTotal: number;
  estadoReserva: EstadoReserva;
  estadoPago: EstadoPago;
  fechaReserva: string;
  requiereRevisionManual: boolean;
  salidaId: number;
  precioUnitario: number;
  metodoPago: MetodoPago;
  numeroVersion: number;
  fechaVencimientoCorreccion: string | null;
  reenvioUtilizado: boolean;
  motivoObservacion: string | null;
  permiteReenvio: boolean;
  resultadoCierre: ResultadoCierre | null;
  detalleAdministrativo: DetalleAdministrativoResponse | null;
  devolucion?: DevolucionResumenResponse | null;
}

export interface ReservasPaginaResponse {
  content: ReservaResumenResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface DisponibilidadSalidaResponse {
  cuposTotales: number;
  cuposDisponibles: number;
  permiteReservar: boolean;
}

// Canal oficial de atención para orientar al cliente si pagó y no logró reservar.
export const CANAL_OFICIAL_AGENCIA = {
  nombre: 'Soporte VivaPeru',
  telefono: '+51 999 000 000',
  whatsapp: 'https://wa.me/51999000000',
  email: 'soporte@vivaperu.pe'
} as const;
