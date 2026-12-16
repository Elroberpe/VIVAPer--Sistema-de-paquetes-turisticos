import { Observable } from 'rxjs';
import {
  IngresosAnualesDashboard,
  MontoDashboard,
  PendientesDashboard,
  PeriodoDashboard,
  RankingDashboard,
  ReservasAnualesDashboard
} from '../models/dashboard';

// Contrato de acceso a datos del Dashboard gerencial.
export abstract class DashboardRepository {
  abstract ingresos(periodo: PeriodoDashboard): Observable<MontoDashboard>;
  abstract egresos(periodo: PeriodoDashboard): Observable<MontoDashboard>;
  abstract ingresosPorMes(anio: number): Observable<IngresosAnualesDashboard>;
  abstract reservasPorMes(anio: number): Observable<ReservasAnualesDashboard>;
  abstract paquetes(periodo: PeriodoDashboard): Observable<RankingDashboard>;
  abstract destinos(periodo: PeriodoDashboard): Observable<RankingDashboard>;
  abstract pendientes(): Observable<PendientesDashboard>;
}
