import { Observable } from 'rxjs';
import {
  IngresosAnualesDashboard,
  MontoDashboard,
  PeriodoDashboard,
  RankingDashboard
} from '../models/dashboard';

// Contrato de acceso a datos del Dashboard; crecerá conforme se integren los demás endpoints.
export abstract class DashboardRepository {
  abstract ingresos(periodo: PeriodoDashboard): Observable<MontoDashboard>;
  abstract egresos(periodo: PeriodoDashboard): Observable<MontoDashboard>;
  abstract ingresosPorMes(anio: number): Observable<IngresosAnualesDashboard>;
  abstract paquetes(periodo: PeriodoDashboard): Observable<RankingDashboard>;
  abstract destinos(periodo: PeriodoDashboard): Observable<RankingDashboard>;
}
