import { beforeEach, describe, expect, it, vi } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { Subject, of, throwError } from 'rxjs';
import { DashboardAdmin } from './dashboard';
import { DashboardRepository } from '../../data-access/dashboard.repository';
import { DASHBOARD_AHORA, PeriodoDashboard, RankingDashboard } from '../../models/dashboard';

describe('DashboardAdmin', () => {
  let paquetesMock: ReturnType<typeof vi.fn<(periodo: PeriodoDashboard) => ReturnType<DashboardRepository['paquetes']>>>;
  let destinosMock: ReturnType<typeof vi.fn<(periodo: PeriodoDashboard) => ReturnType<DashboardRepository['destinos']>>>;

  const rankingPaquetes: RankingDashboard = {
    anio: 2026,
    mes: 12,
    consultadoEn: '2026-12-14T10:00:00-05:00',
    resultados: [{ id: 10, nombre: 'Machu Picchu Clásico', cantidadReservas: 18 }]
  };

  const rankingDestinos: RankingDashboard = {
    anio: 2026,
    mes: 12,
    consultadoEn: '2026-12-14T10:00:00-05:00',
    resultados: [{ id: 3, nombre: 'Cusco', cantidadReservas: 29 }]
  };

  beforeEach(() => {
    paquetesMock = vi.fn(() => of(rankingPaquetes));
    destinosMock = vi.fn(() => of(rankingDestinos));

    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: 'admin/dashboard', component: DashboardAdmin }]),
        { provide: DASHBOARD_AHORA, useValue: new Date('2026-12-14T15:00:00Z') },
        {
          provide: DashboardRepository,
          useValue: {
            paquetes: (periodo: PeriodoDashboard) => paquetesMock(periodo),
            destinos: (periodo: PeriodoDashboard) => destinosMock(periodo)
          }
        }
      ]
    });
  });

  it('muestra los dos rankings reales y marca como no disponibles los bloques pendientes', async () => {
    const harness = await RouterTestingHarness.create('/admin/dashboard');
    const texto = harness.routeNativeElement?.textContent ?? '';

    expect(paquetesMock).toHaveBeenCalledWith({ anio: 2026, mes: 12 });
    expect(destinosMock).toHaveBeenCalledWith({ anio: 2026, mes: 12 });
    expect(texto).toContain('Machu Picchu Clásico');
    expect(texto).toContain('Cusco');
    expect(texto).not.toContain('Datos de prueba');
    // Los 5 bloques sin backend muestran "No disponible por ahora."
    expect(texto.match(/No disponible por ahora\./g)?.length).toBe(5);
  });

  it('mantiene visible un ranking cuando el otro falla y permite reintentar', async () => {
    paquetesMock.mockReturnValueOnce(throwError(() => new Error('fallo de red')));

    const harness = await RouterTestingHarness.create('/admin/dashboard');
    const elemento = harness.routeNativeElement!;

    expect(elemento.textContent).toContain('No pudimos cargar este indicador. Vuelve a intentarlo.');
    expect(elemento.textContent).toContain('Cusco');

    const botonReintentar = elemento.querySelector<HTMLButtonElement>('button');
    botonReintentar?.click();
    harness.detectChanges();

    expect(paquetesMock).toHaveBeenCalledTimes(2);
    expect(elemento.textContent).toContain('Machu Picchu Clásico');
  });

  it('descarta respuestas antiguas al cambiar el filtro de periodo', async () => {
    const diciembre$ = new Subject<RankingDashboard>();
    const noviembre$ = new Subject<RankingDashboard>();
    paquetesMock.mockImplementation(periodo => (periodo.mes === 12 ? diciembre$ : noviembre$));

    const harness = await RouterTestingHarness.create('/admin/dashboard');
    await harness.navigateByUrl('/admin/dashboard?anio=2026&mes=11');

    // Llega primero la respuesta nueva y luego la vieja; debe conservarse la nueva.
    noviembre$.next({
      anio: 2026,
      mes: 11,
      consultadoEn: '2026-12-14T10:00:00-05:00',
      resultados: [{ id: 20, nombre: 'Tour Noviembre', cantidadReservas: 5 }]
    });
    diciembre$.next(rankingPaquetes);
    harness.detectChanges();

    const texto = harness.routeNativeElement?.textContent ?? '';
    expect(texto).toContain('Tour Noviembre');
    expect(texto).not.toContain('Machu Picchu Clásico');
  });
});
