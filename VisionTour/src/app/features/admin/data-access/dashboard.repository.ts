import { Observable } from 'rxjs';
import { PeriodoDashboard, RankingDashboard } from '../models/dashboard';

// Contrato de acceso a datos del Dashboard; crecerá conforme se integren los demás endpoints.
export abstract class DashboardRepository {
  abstract paquetes(periodo: PeriodoDashboard): Observable<RankingDashboard>;
  abstract destinos(periodo: PeriodoDashboard): Observable<RankingDashboard>;
}
