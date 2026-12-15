import { InjectionToken } from '@angular/core';

// Reloj inyectable para calcular el periodo actual en pruebas sin depender del reloj del sistema.
export const DASHBOARD_AHORA = new InjectionToken<Date>('DASHBOARD_AHORA', {
  providedIn: 'root',
  factory: () => new Date()
});

export interface PeriodoDashboard {
  anio: number;
  mes: number;
}

// Respuesta de montos mensuales (ingresos confirmados y egresos por devoluciones).
export interface MontoDashboard extends PeriodoDashboard {
  moneda: 'PEN';
  total: number;
  consultadoEn: string;
}

// Monto mensual dentro de la serie anual; null representa un mes futuro sin datos.
export interface MesIngresosDashboard {
  mes: number;
  total: number | null;
}

// Serie anual de ingresos confirmados por mes (enero a diciembre).
export interface IngresosAnualesDashboard {
  anio: number;
  moneda: 'PEN';
  meses: MesIngresosDashboard[];
  consultadoEn: string;
}

// Estructura común para los rankings (paquetes y destinos) que consume la vista.
export interface ElementoRankingDashboard {
  id: number;
  nombre: string;
  cantidadReservas: number;
}

export interface RankingDashboard extends PeriodoDashboard {
  resultados: ElementoRankingDashboard[];
  consultadoEn: string;
}

export interface EstadoDashboard<T> {
  cargando: boolean;
  error: string;
  datos: T | null;
}

export const MESES_DASHBOARD = [
  'Enero', 'Febrero', 'Marzo', 'Abril', 'Mayo', 'Junio',
  'Julio', 'Agosto', 'Septiembre', 'Octubre', 'Noviembre', 'Diciembre'
];

// Calcula año, mes y día en la zona horaria oficial de negocio (America/Lima).
export function periodoEnPeru(fecha: Date): PeriodoDashboard & { dia: number } {
  const partes = new Intl.DateTimeFormat('en', {
    timeZone: 'America/Lima',
    year: 'numeric',
    month: 'numeric',
    day: 'numeric'
  }).formatToParts(fecha);
  const valor = (tipo: string) => Number(partes.find(parte => parte.type === tipo)?.value ?? 0);
  return { anio: valor('year'), mes: valor('month'), dia: valor('day') };
}
