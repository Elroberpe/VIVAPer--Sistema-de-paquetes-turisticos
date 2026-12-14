import { EstadoPaquete } from '../../paquetes/models/paquete-api';
import { CuentaReceptora, EstadoDevolucion, EstadoPago, EstadoReserva, MetodoPago } from '../../reservas/models/reserva';

/** Tipos de reporte mensual soportados por el backend (/api/admin/reportes). */
export type TipoReporte = 'INGRESOS' | 'DEVOLUCIONES' | 'RESERVAS' | 'PAGOS' | 'PAQUETES' | 'DESTINOS';

/** Formatos de exportación habilitados (sin PDF en Sprint 3). */
export type FormatoReporte = 'XLSX' | 'CSV';

export interface PeriodoReporteResponse {
  anio: number;
  mes: number;
}

export interface ArchivoDescargaReporte {
  blob: Blob;
  nombreArchivo: string;
}

// 1. INGRESOS
export interface FilaIngresoReporte {
  fechaAprobacion: string;
  reservaId: number;
  cliente: string;
  paquete: string;
  fechaSalida: string;
  metodoPago: MetodoPago;
  cuentaReceptora: CuentaReceptora | null;
  referenciaOperacion: string | null;
  montoIngresado: number;
}

export interface ResumenIngresosReporte {
  cantidadCobros: number;
  totalIngresosBrutos: number;
  totalEgresosDevoluciones: number;
  ingresoNeto: number;
}

export interface ReporteIngresosResponse {
  periodo: PeriodoReporteResponse;
  filas: FilaIngresoReporte[];
  resumen: ResumenIngresosReporte;
}

// 2. DEVOLUCIONES
export interface FilaDevolucionReporte {
  devolucionId: number;
  reservaId: number;
  cliente: string;
  paquete: string;
  estado: EstadoDevolucion;
  fechaSolicitud: string;
  fechaDevolucion: string | null;
  metodoDevolucion: MetodoPago | null;
  cuentaOrigen: CuentaReceptora | null;
  referenciaOperacion: string | null;
  montoDevuelto: number;
}

export interface ResumenDevolucionesReporte {
  totalDevoluciones: number;
  totalDevueltoCompletadas: number;
  totalPendientePorTransferir: number;
}

export interface ReporteDevolucionesResponse {
  periodo: PeriodoReporteResponse;
  filas: FilaDevolucionReporte[];
  resumen: ResumenDevolucionesReporte;
}

// 3. RESERVAS
export interface FilaReservaReporte {
  reservaId: number;
  fechaReserva: string;
  cliente: string;
  paquete: string;
  destino: string;
  fechaSalida: string;
  cantidadPersonas: number;
  precioTotal: number;
  estadoReserva: EstadoReserva;
  estadoPago: EstadoPago | null;
}

export interface ResumenReservasReporte {
  totalReservas: number;
  totalViajeros: number;
  montoConfirmado: number;
}

export interface ReporteReservasResponse {
  periodo: PeriodoReporteResponse;
  filas: FilaReservaReporte[];
  resumen: ResumenReservasReporte;
}

// 4. PAGOS
export interface FilaPagoReporte {
  pagoId: number;
  reservaId: number;
  cliente: string;
  paquete: string;
  montoReserva: number;
  metodoPago: MetodoPago;
  numeroVersion: number;
  estadoPago: EstadoPago;
  fechaEnvio: string;
  fechaRevision: string | null;
  cuentaReceptora: CuentaReceptora | null;
  referenciaOperacion: string | null;
  motivoRechazo: string | null;
}

export interface ResumenPagosReporte {
  totalPagos: number;
  aprobados: number;
  enRevision: number;
  rechazados: number;
}

export interface ReportePagosResponse {
  periodo: PeriodoReporteResponse;
  filas: FilaPagoReporte[];
  resumen: ResumenPagosReporte;
}

// 5. PAQUETES
export interface FilaPaqueteReporte {
  paqueteId: number;
  paquete: string;
  destino: string;
  estadoActual: EstadoPaquete;
  precioActual: number;
  reservasConfirmadas: number;
  viajerosConfirmados: number;
  canceladasOVencidas: number;
  ingresosGenerados: number;
}

export interface ResumenPaquetesReporte {
  totalPaquetes: number;
  totalViajerosConfirmados: number;
  totalIngresosGenerados: number;
}

export interface ReportePaquetesResponse {
  periodo: PeriodoReporteResponse;
  filas: FilaPaqueteReporte[];
  resumen: ResumenPaquetesReporte;
}

// 6. DESTINOS
export interface FilaDestinoReporte {
  destinoId: number;
  destino: string;
  ubicacion: string;
  paquetesPublicados: number;
  reservasConfirmadas: number;
  viajerosConfirmados: number;
  ingresosGenerados: number;
  participacionPorcentaje: number;
}

export interface ResumenDestinosReporte {
  totalDestinos: number;
  totalViajerosConfirmados: number;
  totalIngresosGenerados: number;
}

export interface ReporteDestinosResponse {
  periodo: PeriodoReporteResponse;
  filas: FilaDestinoReporte[];
  resumen: ResumenDestinosReporte;
}
