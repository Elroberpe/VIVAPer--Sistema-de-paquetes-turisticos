import { MetodoPago } from './reserva';

// Datos de demostración indicados para esta entrega. Sustituir por los datos de la agencia antes de recibir pagos reales.
export const DATOS_PAGO: Record<MetodoPago, { titular: string; campos: { etiqueta: string; valor: string }[] }> = {
  YAPE: { titular: 'VivaPeru (ejemplo)', campos: [{ etiqueta: 'Número de Yape', valor: '123456789' }] },
  PLIN: { titular: 'VivaPeru (ejemplo)', campos: [{ etiqueta: 'Número de Plin', valor: '123456789' }] },
  TRANSFERENCIA: {
    titular: 'VivaPeru (ejemplo)',
    campos: [
      { etiqueta: 'Banco', valor: 'Banco de ejemplo' },
      { etiqueta: 'Número de cuenta', valor: '12345678901234' },
      { etiqueta: 'CCI', valor: '12345678901234567890' }
    ]
  }
};
