import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { map } from 'rxjs';
import {
  IngresosAnualesDashboard,
  MontoDashboard,
  PendientesDashboard,
  PeriodoDashboard,
  RankingDashboard,
  ReservaPendienteDashboard,
  ReservasAnualesDashboard
} from '../models/dashboard';
import { DashboardRepository } from './dashboard.repository';

// DTOs exactos que retorna el backend en /api/admin/dashboard/*.
interface IngresosPorMesApiResponse {
  anio: number;
  moneda: 'PEN';
  meses: { mes: number; total: number | string | null | undefined }[] | null;
  consultadoEn: string;
}

interface ReservasPorMesApiResponse {
  anio: number;
  meses: { mes: number; cantidadReservas: number | string | null | undefined }[] | null;
  consultadoEn: string;
}

interface PendientesRevisionApiResponse {
  total: number | string | null | undefined;
  reservas: (Omit<ReservaPendienteDashboard, 'importe'> & { importe: number | string | null | undefined })[] | null;
  consultadoEn: string;
}

interface PaquetesMasSolicitadosApiResponse {
  anio: number;
  mes: number;
  resultados: { paqueteId: number; nombre: string; cantidadReservas: number }[] | null;
  consultadoEn: string;
}

interface DestinosMasSolicitadosApiResponse {
  anio: number;
  mes: number;
  resultados: { destinoId: number; nombre: string; cantidadReservas: number }[] | null;
  consultadoEn: string;
}

@Injectable()
export class DashboardApiRepository extends DashboardRepository {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/admin/dashboard';

  // Consulta el total mensual de ingresos con pago aprobado.
  override ingresos(periodo: PeriodoDashboard) {
    return this.consultarMonto('ingresos-confirmados', periodo);
  }

  // Consulta el total mensual de egresos por devoluciones completadas.
  override egresos(periodo: PeriodoDashboard) {
    return this.consultarMonto('egresos-devoluciones', periodo);
  }

  // Consulta la serie anual de ingresos confirmados por mes (enero a diciembre).
  override ingresosPorMes(anio: number) {
    const params = new HttpParams().set('anio', anio);
    return this.http
      .get<IngresosPorMesApiResponse>(`${this.baseUrl}/ingresos-por-mes`, { params })
      .pipe(
        // Conserva null para meses futuros y normaliza a número los meses con monto.
        map((respuesta): IngresosAnualesDashboard => ({
          anio: respuesta.anio,
          moneda: respuesta.moneda,
          consultadoEn: respuesta.consultadoEn,
          meses: (respuesta.meses ?? []).map(item => ({
            mes: item.mes,
            total: item.total === null || item.total === undefined ? null : Number(item.total)
          }))
        }))
      );
  }

  // Consulta la serie anual de reservas por mes (enero a diciembre).
  override reservasPorMes(anio: number) {
    const params = new HttpParams().set('anio', anio);
    return this.http
      .get<ReservasPorMesApiResponse>(`${this.baseUrl}/reservas-por-mes`, { params })
      .pipe(
        // Conserva null para meses futuros y normaliza a número la cantidad de reservas.
        map((respuesta): ReservasAnualesDashboard => ({
          anio: respuesta.anio,
          consultadoEn: respuesta.consultadoEn,
          meses: (respuesta.meses ?? []).map(item => ({
            mes: item.mes,
            cantidadReservas:
              item.cantidadReservas === null || item.cantidadReservas === undefined
                ? null
                : Number(item.cantidadReservas)
          }))
        }))
      );
  }

  override paquetes(periodo: PeriodoDashboard) {
    return this.http
      .get<PaquetesMasSolicitadosApiResponse>(`${this.baseUrl}/paquetes-mas-solicitados`, {
        params: this.parametrosPeriodo(periodo)
      })
      .pipe(
        // Mapea paqueteId al campo común id usado por el componente de ranking.
        map((respuesta): RankingDashboard => ({
          anio: respuesta.anio,
          mes: respuesta.mes,
          consultadoEn: respuesta.consultadoEn,
          resultados: (respuesta.resultados ?? []).map(item => ({
            id: item.paqueteId,
            nombre: item.nombre,
            cantidadReservas: item.cantidadReservas
          }))
        }))
      );
  }

  override destinos(periodo: PeriodoDashboard) {
    return this.http
      .get<DestinosMasSolicitadosApiResponse>(`${this.baseUrl}/destinos-mas-solicitados`, {
        params: this.parametrosPeriodo(periodo)
      })
      .pipe(
        // Mapea destinoId al campo común id usado por el componente de ranking.
        map((respuesta): RankingDashboard => ({
          anio: respuesta.anio,
          mes: respuesta.mes,
          consultadoEn: respuesta.consultadoEn,
          resultados: (respuesta.resultados ?? []).map(item => ({
            id: item.destinoId,
            nombre: item.nombre,
            cantidadReservas: item.cantidadReservas
          }))
        }))
      );
  }

  // Consulta las reservas pendientes de revisión administrativa sin depender del filtro de periodo.
  override pendientes() {
    return this.http
      .get<PendientesRevisionApiResponse>(`${this.baseUrl}/reservas-pendientes-revision`)
      .pipe(
        // Normaliza la lista, el total general y los importes numéricos.
        map((respuesta): PendientesDashboard => {
          const reservas: ReservaPendienteDashboard[] = (respuesta.reservas ?? []).map(item => ({
            ...item,
            importe: Number(item.importe ?? 0)
          }));
          return {
            total: Number(respuesta.total ?? reservas.length),
            reservas,
            consultadoEn: respuesta.consultadoEn
          };
        })
      );
  }

  private consultarMonto(ruta: string, periodo: PeriodoDashboard) {
    return this.http
      .get<MontoDashboard>(`${this.baseUrl}/${ruta}`, { params: this.parametrosPeriodo(periodo) })
      .pipe(
        // Garantiza un valor numérico válido aunque llegue nulo o formateado como texto.
        map((respuesta): MontoDashboard => ({
          ...respuesta,
          total: Number(respuesta.total ?? 0)
        }))
      );
  }

  private parametrosPeriodo(periodo: PeriodoDashboard): HttpParams {
    return new HttpParams()
      .set('anio', periodo.anio)
      .set('mes', periodo.mes);
  }
}
