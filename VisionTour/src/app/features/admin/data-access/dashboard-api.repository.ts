import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { map } from 'rxjs';
import { PeriodoDashboard, RankingDashboard } from '../models/dashboard';
import { DashboardRepository } from './dashboard.repository';

// DTOs exactos que retorna el backend en /api/admin/dashboard/*.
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

  private parametrosPeriodo(periodo: PeriodoDashboard): HttpParams {
    return new HttpParams()
      .set('anio', periodo.anio)
      .set('mes', periodo.mes);
  }
}
