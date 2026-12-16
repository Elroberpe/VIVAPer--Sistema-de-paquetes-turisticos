import { Observable } from 'rxjs';
import {
  ArchivoDescargaReporte,
  FormatoReporte,
  ReporteDestinosResponse,
  ReporteDevolucionesResponse,
  ReporteIngresosResponse,
  ReportePagosResponse,
  ReportePaquetesResponse,
  ReporteReservasResponse,
  TipoReporte
} from '../models/reporte-api';

/** Contrato de acceso a datos para los reportes administrativos mensuales. */
export abstract class ReportesRepository {
  abstract obtenerIngresos(anio: number, mes: number): Observable<ReporteIngresosResponse>;
  abstract obtenerDevoluciones(anio: number, mes: number): Observable<ReporteDevolucionesResponse>;
  abstract obtenerReservas(anio: number, mes: number): Observable<ReporteReservasResponse>;
  abstract obtenerPagos(anio: number, mes: number): Observable<ReportePagosResponse>;
  abstract obtenerPaquetes(anio: number, mes: number): Observable<ReportePaquetesResponse>;
  abstract obtenerDestinos(anio: number, mes: number): Observable<ReporteDestinosResponse>;
  abstract exportar(tipo: TipoReporte, anio: number, mes: number, formato: FormatoReporte): Observable<ArchivoDescargaReporte>;
}
