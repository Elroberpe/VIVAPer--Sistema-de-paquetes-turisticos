import {
  AccionReserva,
  CuentaReceptora,
  EstadoComprobante,
  EstadoDevolucion,
  EstadoPago,
  EstadoReserva,
  MetodoPago,
  ResultadoCierre
} from './reserva';

// Etiquetas legibles compartidas entre el módulo del cliente y el panel administrativo.
export const ETIQUETAS_ESTADO_RESERVA: Record<EstadoReserva, string> = {
  PENDIENTE: 'Pendiente',
  OBSERVADA: 'Observada',
  CONFIRMADA: 'Confirmada',
  VENCIDA: 'Vencida',
  CANCELADA: 'Cancelada'
};

export const ETIQUETAS_ESTADO_PAGO: Record<EstadoPago, string> = {
  EN_REVISION: 'En revisión',
  RECHAZADO: 'Rechazado',
  APROBADO: 'Aprobado',
  DEVUELTO: 'Devuelto'
};

export const ETIQUETAS_ESTADO_COMPROBANTE: Record<EstadoComprobante, string> = {
  EN_REVISION: 'En revisión',
  RECHAZADO: 'Rechazado',
  APROBADO: 'Aprobado'
};

export const ETIQUETAS_METODO_PAGO: Record<MetodoPago, string> = {
  YAPE: 'Yape',
  PLIN: 'Plin',
  TRANSFERENCIA: 'Transferencia bancaria'
};

export const OPCIONES_METODO_PAGO: { valor: MetodoPago; etiqueta: string }[] = [
  { valor: 'YAPE', etiqueta: 'Yape' },
  { valor: 'PLIN', etiqueta: 'Plin' },
  { valor: 'TRANSFERENCIA', etiqueta: 'Transferencia bancaria' }
];

export const OPCIONES_CUENTA_RECEPTORA: { valor: CuentaReceptora; etiqueta: string }[] = [
  { valor: 'BCP_01', etiqueta: 'BCP (BCP_01)' },
  { valor: 'INTERBANK_01', etiqueta: 'Interbank (INTERBANK_01)' }
];

export const ETIQUETAS_ACCION_RESERVA: Record<AccionReserva, string> = {
  RETENCION: 'Retención',
  CONFIRMACION: 'Confirmación',
  CANCELACION: 'Cancelación',
  VENCIMIENTO: 'Vencimiento',
  DEVOLUCION: 'Devolución registrada'
};

export const ETIQUETAS_ESTADO_DEVOLUCION: Record<EstadoDevolucion, string> = {
  PENDIENTE: 'Devolución pendiente',
  COMPLETADA: 'Devolución completada'
};

export const ETIQUETAS_CUENTA_RECEPTORA: Record<CuentaReceptora, string> = {
  BCP_01: 'BCP (BCP_01)',
  INTERBANK_01: 'Interbank (INTERBANK_01)'
};

export const ETIQUETAS_RESULTADO_CIERRE: Record<ResultadoCierre, string> = {
  SIN_ABONO: 'Cancelada sin abono verificado',
  CORRECCION_VENCIDA: 'Plazo de corrección vencido',
  CON_DEVOLUCION: 'Cancelada (con devolución)',
  SIN_DEVOLUCION: 'Cancelada (sin devolución)'
};

export function claseEstadoReserva(estado: EstadoReserva): string {
  switch (estado) {
    case 'CONFIRMADA': return 'badge-success';
    case 'PENDIENTE': return 'badge-pending';
    case 'OBSERVADA': return 'badge-warning';
    case 'VENCIDA':
    case 'CANCELADA': return 'badge-danger';
  }
}

export function claseEstadoPago(estado: EstadoPago | EstadoComprobante): string {
  switch (estado) {
    case 'APROBADO': return 'badge-success';
    case 'EN_REVISION': return 'badge-pending';
    case 'RECHAZADO': return 'badge-danger';
    case 'DEVUELTO': return 'badge-neutral';
  }
}

export function claseEstadoDevolucion(estado: EstadoDevolucion): string {
  return estado === 'COMPLETADA' ? 'badge-success' : 'badge-warning';
}
