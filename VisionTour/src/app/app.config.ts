import { ApplicationConfig, LOCALE_ID } from '@angular/core';
import { registerLocaleData } from '@angular/common';
import { provideHttpClient, withInterceptors, withXsrfConfiguration } from '@angular/common/http';
import localeEsPe from '@angular/common/locales/es-PE';
import { provideRouter, withInMemoryScrolling } from '@angular/router';
import { routes } from './app.routes';
import { PaquetesRepository } from './features/paquetes/data-access/paquetes.repository';
import { PaquetesApiRepository } from './features/paquetes/data-access/paquetes-api.repository';
import { ReservasRepository } from './features/reservas/data-access/reservas.repository';
import { ReservasApiRepository } from './features/reservas/data-access/reservas-api.repository';
import { PagosRepository } from './features/reservas/data-access/pagos.repository';
import { PagosApiRepository } from './features/reservas/data-access/pagos-api.repository';
import { AuthRepository } from './features/auth/data-access/auth.repository';
import { AuthApiRepository } from './features/auth/data-access/auth-api.repository';
import { authInterceptor } from './core/auth/auth.interceptor';
import { AdminRepository } from './features/admin/data-access/admin.repository';
import { AdminMockRepository } from './features/admin/data-access/admin-mock.repository';
import { ServiciosRepository } from './features/admin/data-access/servicios.repository';
import { ServiciosApiRepository } from './features/admin/data-access/servicios-api.repository';
import { ProveedoresRepository } from './features/admin/data-access/proveedores.repository';
import { ProveedoresApiRepository } from './features/admin/data-access/proveedores-api.repository';
import { DestinosRepository } from './features/destinos/data-access/destinos.repository';
import { DestinosApiRepository } from './features/destinos/data-access/destinos-api.repository';
import { DashboardRepository } from './features/admin/data-access/dashboard.repository';
import { DashboardApiRepository } from './features/admin/data-access/dashboard-api.repository';
import { ReportesRepository } from './features/admin/data-access/reportes.repository';
import { ReportesApiRepository } from './features/admin/data-access/reportes-api.repository';

registerLocaleData(localeEsPe);
export const appConfig: ApplicationConfig = {
  providers: [
    { provide: LOCALE_ID, useValue: 'es-PE' },
    { provide: PaquetesRepository, useClass: PaquetesApiRepository },
    { provide: ReservasRepository, useClass: ReservasApiRepository },
    { provide: PagosRepository, useClass: PagosApiRepository },
    provideHttpClient(withInterceptors([authInterceptor]), withXsrfConfiguration({ cookieName: 'XSRF-TOKEN', headerName: 'X-XSRF-TOKEN' })),
    { provide: AuthRepository, useClass: AuthApiRepository },
    { provide: AdminRepository, useClass: AdminMockRepository },
    { provide: ServiciosRepository, useClass: ServiciosApiRepository },
    { provide: ProveedoresRepository, useClass: ProveedoresApiRepository },
    { provide: DestinosRepository, useClass: DestinosApiRepository },
    { provide: DashboardRepository, useClass: DashboardApiRepository },
    { provide: ReportesRepository, useClass: ReportesApiRepository },
    provideRouter(routes, withInMemoryScrolling({ scrollPositionRestoration: 'enabled', anchorScrolling: 'enabled' }))
  ]
};
