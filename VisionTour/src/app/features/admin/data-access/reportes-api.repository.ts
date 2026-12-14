import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { map } from 'rxjs';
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
import { ReportesRepository } from './reportes.repository';

@Injectable()
export class ReportesApiRepository extends ReportesRepository {
  private readonly http = inject(HttpClient);
  private readonly urlBase = '/api/admin/reportes';

  override obtenerIngresos(anio: number, mes: number) {
    return this.http.get<ReporteIngresosResponse>(`${this.urlBase}/ingresos`, { params: this.paramsPeriodo(anio, mes) });
  }

  override obtenerDevoluciones(anio: number, mes: number) {
    return this.http.get<ReporteDevolucionesResponse>(`${this.urlBase}/devoluciones`, { params: this.paramsPeriodo(anio, mes) });
  }

  override obtenerReservas(anio: number, mes: number) {
    return this.http.get<ReporteReservasResponse>(`${this.urlBase}/reservas`, { params: this.paramsPeriodo(anio, mes) });
  }

  override obtenerPagos(anio: number, mes: number) {
    return this.http.get<ReportePagosResponse>(`${this.urlBase}/pagos`, { params: this.paramsPeriodo(anio, mes) });
  }

  override obtenerPaquetes(anio: number, mes: number) {
    return this.http.get<ReportePaquetesResponse>(`${this.urlBase}/paquetes`, { params: this.paramsPeriodo(anio, mes) });
  }

  override obtenerDestinos(anio: number, mes: number) {
    return this.http.get<ReporteDestinosResponse>(`${this.urlBase}/destinos`, { params: this.paramsPeriodo(anio, mes) });
  }

  override exportar(tipo: TipoReporte, anio: number, mes: number, formato: FormatoReporte) {
    const params = this.paramsPeriodo(anio, mes).set('formato', formato);
    return this.http.get(`${this.urlBase}/${tipo}/exportar`, {
      params,
      responseType: 'blob',
      observe: 'response'
    }).pipe(
      map((resp): ArchivoDescargaReporte => {
        const disposicion = resp.headers.get('Content-Disposition') ?? '';
        const match = /filename="([^"]+)"/.exec(disposicion);
        const ext = formato === 'XLSX' ? 'xlsx' : 'csv';
        const respaldo = `reporte_${tipo.toLowerCase()}_${anio}_${String(mes).padStart(2, '0')}.${ext}`;
        return {
          blob: resp.body ?? new Blob(),
          nombreArchivo: match?.[1] || respaldo
        };
      })
    );
  }

  private paramsPeriodo(anio: number, mes: number) {
    return new HttpParams().set('anio', String(anio)).set('mes', String(mes));
  }
}
