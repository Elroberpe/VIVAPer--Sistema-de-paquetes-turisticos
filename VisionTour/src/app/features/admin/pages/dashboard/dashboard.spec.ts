import { beforeEach, describe, expect, it, vi } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { Subject, of, throwError } from 'rxjs';
import { DashboardAdmin } from './dashboard';
import { DashboardRepository } from '../../data-access/dashboard.repository';
import {
  DASHBOARD_AHORA,
  IngresosAnualesDashboard,
  MontoDashboard,
  PendientesDashboard,
  PeriodoDashboard,
  RankingDashboard,
  ReservasAnualesDashboard
} from '../../models/dashboard';

describe('DashboardAdmin', () => {
  let ingresosMock: ReturnType<typeof vi.fn<(periodo: PeriodoDashboard) => ReturnType<DashboardRepository['ingresos']>>>;
  let egresosMock: ReturnType<typeof vi.fn<(periodo: PeriodoDashboard) => ReturnType<DashboardRepository['egresos']>>>;
  let ingresosPorMesMock: ReturnType<typeof vi.fn<(anio: number) => ReturnType<DashboardRepository['ingresosPorMes']>>>;
  let reservasPorMesMock: ReturnType<typeof vi.fn<(anio: number) => ReturnType<DashboardRepository['reservasPorMes']>>>;
  let paquetesMock: ReturnType<typeof vi.fn<(periodo: PeriodoDashboard) => ReturnType<DashboardRepository['paquetes']>>>;
  let destinosMock: ReturnType<typeof vi.fn<(periodo: PeriodoDashboard) => ReturnType<DashboardRepository['destinos']>>>;
  let pendientesMock: ReturnType<typeof vi.fn<() => ReturnType<DashboardRepository['pendientes']>>>;

  const montoIngresos: MontoDashboard = {
    anio: 2026,
    mes: 12,
    moneda: 'PEN',
    total: 3200,
    consultadoEn: '2026-12-14T10:00:00-05:00'
  };

  const montoEgresos: MontoDashboard = {
    anio: 2026,
    mes: 12,
    moneda: 'PEN',
    total: 560,
    consultadoEn: '2026-12-14T10:00:00-05:00'
  };

  const serieIngresos: IngresosAnualesDashboard = {
    anio: 2026,
    moneda: 'PEN',
    consultadoEn: '2026-12-14T10:00:00-05:00',
    meses: [
      { mes: 1, total: 1800 },
      { mes: 2, total: 2150.5 },
      { mes: 3, total: 0 },
      { mes: 4, total: 3100 },
      { mes: 5, total: 2900 },
      { mes: 6, total: 3400 },
      { mes: 7, total: 4200 },
      { mes: 8, total: 3800 },
      { mes: 9, total: 2700 },
      { mes: 10, total: 3150 },
      { mes: 11, total: 2950 },
      { mes: 12, total: null }
    ]
  };

  const serieReservas: ReservasAnualesDashboard = {
    anio: 2026,
    consultadoEn: '2026-12-14T10:00:00-05:00',
    meses: [
      { mes: 1, cantidadReservas: 12 },
      { mes: 2, cantidadReservas: 15 },
      { mes: 3, cantidadReservas: 0 },
      { mes: 4, cantidadReservas: 19 },
      { mes: 5, cantidadReservas: 17 },
      { mes: 6, cantidadReservas: 21 },
      { mes: 7, cantidadReservas: 24 },
      { mes: 8, cantidadReservas: 20 },
      { mes: 9, cantidadReservas: 14 },
      { mes: 10, cantidadReservas: 16 },
      { mes: 11, cantidadReservas: 18 },
      { mes: 12, cantidadReservas: null }
    ]
  };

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

  const listadoPendientes: PendientesDashboard = {
    total: 2,
    consultadoEn: '2026-12-14T10:00:00-05:00',
    reservas: [
      {
        id: 104,
        cliente: 'Ana Torres',
        paquete: 'Machu Picchu Clásico',
        fechaReserva: '2026-12-10T14:30:00-05:00',
        fechaSalida: '2027-01-15',
        cantidadPersonas: 2,
        importe: 1600,
        estadoReserva: 'PENDIENTE',
        estadoPago: 'EN_REVISION',
        tipoRevision: 'COMPROBANTE'
      },
      {
        id: 108,
        cliente: 'Luis Paredes',
        paquete: 'Valle Sagrado Full Day',
        fechaReserva: '2026-12-11T09:15:00-05:00',
        fechaSalida: '2027-02-04',
        cantidadPersonas: 3,
        importe: 950,
        estadoReserva: 'OBSERVADA',
        estadoPago: 'RECHAZADO',
        tipoRevision: 'RESOLUCION_MANUAL'
      }
    ]
  };

  beforeEach(() => {
    ingresosMock = vi.fn(() => of(montoIngresos));
    egresosMock = vi.fn(() => of(montoEgresos));
    ingresosPorMesMock = vi.fn(() => of(serieIngresos));
    reservasPorMesMock = vi.fn(() => of(serieReservas));
    paquetesMock = vi.fn(() => of(rankingPaquetes));
    destinosMock = vi.fn(() => of(rankingDestinos));
    pendientesMock = vi.fn(() => of(listadoPendientes));

    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: 'admin/dashboard', component: DashboardAdmin }]),
        { provide: DASHBOARD_AHORA, useValue: new Date('2026-12-14T15:00:00Z') },
        {
          provide: DashboardRepository,
          useValue: {
            ingresos: (periodo: PeriodoDashboard) => ingresosMock(periodo),
            egresos: (periodo: PeriodoDashboard) => egresosMock(periodo),
            ingresosPorMes: (anio: number) => ingresosPorMesMock(anio),
            reservasPorMes: (anio: number) => reservasPorMesMock(anio),
            paquetes: (periodo: PeriodoDashboard) => paquetesMock(periodo),
            destinos: (periodo: PeriodoDashboard) => destinosMock(periodo),
            pendientes: () => pendientesMock()
          }
        }
      ]
    });
  });

  it('muestra todos los indicadores del dashboard conectados al backend sin bloques pendientes', async () => {
    const harness = await RouterTestingHarness.create('/admin/dashboard');
    const elemento = harness.routeNativeElement!;
    const texto = elemento.textContent ?? '';

    expect(ingresosMock).toHaveBeenCalledWith({ anio: 2026, mes: 12 });
    expect(egresosMock).toHaveBeenCalledWith({ anio: 2026, mes: 12 });
    expect(ingresosPorMesMock).toHaveBeenCalledWith(2026);
    expect(reservasPorMesMock).toHaveBeenCalledWith(2026);
    expect(paquetesMock).toHaveBeenCalledWith({ anio: 2026, mes: 12 });
    expect(destinosMock).toHaveBeenCalledWith({ anio: 2026, mes: 12 });
    expect(pendientesMock).toHaveBeenCalledTimes(1);

    expect(texto).toContain('3,200.00');
    expect(texto).toContain('560.00');
    expect(texto).toContain('Machu Picchu Clásico');
    expect(texto).toContain('Cusco');
    expect(texto).not.toContain('Datos de prueba');
    expect(texto).not.toContain('No disponible por ahora.');

    // Verifica ambos gráficos anuales SVG y sus tablas accesibles.
    expect(elemento.querySelectorAll('vp-dashboard-grafico svg').length).toBe(2);
    expect(elemento.querySelector('#grafico-ingresos table caption')?.textContent).toContain('Ingresos por mes de 2026');
    expect(elemento.querySelector('#grafico-reservas table caption')?.textContent).toContain('Reservas por mes de 2026');
    expect(texto).toContain('2,150.50');
    expect(texto).toContain('Sin datos');

    // Verifica listado de reservas pendientes, enlace al detalle y fechaSalida sin desfase de día.
    const panelPendientes = elemento.querySelector('section[aria-labelledby="pendientes-titulo"]');
    const textoPendientes = panelPendientes?.textContent ?? '';
    expect(panelPendientes?.querySelector('h2 span')?.textContent?.trim()).toBe('2');
    expect(textoPendientes).toContain('#104');
    expect(textoPendientes).toContain('Ana Torres');
    expect(textoPendientes).toContain('15/01/2027');
    expect(textoPendientes).toContain('1,600.00');
    expect(textoPendientes).toContain('Comprobante');
    expect(textoPendientes).toContain('Revisión manual');
    expect(panelPendientes?.querySelector('a[href="/admin/reservas/104"]')).not.toBeNull();
  });

  it('mantiene independientes los filtros de anioIngresos y anioReservas y no recarga pendientes al cambiar filtros', async () => {
    const harness = await RouterTestingHarness.create('/admin/dashboard');
    expect(ingresosPorMesMock).toHaveBeenCalledTimes(1);
    expect(reservasPorMesMock).toHaveBeenCalledTimes(1);
    expect(pendientesMock).toHaveBeenCalledTimes(1);

    // Cambiar mes/año del filtro mensual no debe volver a consultar los gráficos anuales ni pendientes.
    await harness.navigateByUrl('/admin/dashboard?anio=2025&mes=10');
    expect(ingresosMock).toHaveBeenLastCalledWith({ anio: 2025, mes: 10 });
    expect(ingresosPorMesMock).toHaveBeenCalledTimes(1);
    expect(reservasPorMesMock).toHaveBeenCalledTimes(1);
    expect(pendientesMock).toHaveBeenCalledTimes(1);

    // Cambiar anioIngresos solo vuelve a consultar ingresosPorMes.
    await harness.navigateByUrl('/admin/dashboard?anio=2025&mes=10&anioIngresos=2024');
    expect(ingresosPorMesMock).toHaveBeenCalledTimes(2);
    expect(ingresosPorMesMock).toHaveBeenLastCalledWith(2024);
    expect(reservasPorMesMock).toHaveBeenCalledTimes(1);
    expect(pendientesMock).toHaveBeenCalledTimes(1);

    // Cambiar anioReservas solo vuelve a consultar reservasPorMes.
    await harness.navigateByUrl('/admin/dashboard?anio=2025&mes=10&anioIngresos=2024&anioReservas=2023');
    expect(reservasPorMesMock).toHaveBeenCalledTimes(2);
    expect(reservasPorMesMock).toHaveBeenLastCalledWith(2023);
    expect(ingresosPorMesMock).toHaveBeenCalledTimes(2);
    expect(pendientesMock).toHaveBeenCalledTimes(1);
  });

  it('mantiene visibles los demás indicadores cuando reservas por mes falla y permite reintentar', async () => {
    reservasPorMesMock.mockReturnValueOnce(throwError(() => new Error('fallo de red')));

    const harness = await RouterTestingHarness.create('/admin/dashboard');
    const elemento = harness.routeNativeElement!;
    const panelReservasMes = elemento.querySelector('article[aria-labelledby="reservas-mes-titulo"]');

    expect(panelReservasMes?.textContent).toContain('No pudimos cargar este indicador. Vuelve a intentarlo.');
    expect(elemento.textContent).toContain('3,200.00');
    expect(elemento.textContent).toContain('Ana Torres');

    const botonReintentar = panelReservasMes?.querySelector<HTMLButtonElement>('button');
    botonReintentar?.click();
    harness.detectChanges();

    expect(reservasPorMesMock).toHaveBeenCalledTimes(2);
    expect(panelReservasMes?.querySelector('vp-dashboard-grafico svg')).not.toBeNull();
  });

  it('mantiene visibles los demás indicadores cuando pendientes falla y permite reintentar', async () => {
    pendientesMock.mockReturnValueOnce(throwError(() => new Error('fallo de red')));

    const harness = await RouterTestingHarness.create('/admin/dashboard');
    const elemento = harness.routeNativeElement!;
    const panelPendientes = elemento.querySelector('section[aria-labelledby="pendientes-titulo"]');

    expect(panelPendientes?.textContent).toContain('No pudimos cargar este indicador. Vuelve a intentarlo.');
    expect(elemento.textContent).toContain('3,200.00');
    expect(elemento.textContent).toContain('Cusco');

    const botonReintentar = panelPendientes?.querySelector<HTMLButtonElement>('button');
    botonReintentar?.click();
    harness.detectChanges();

    expect(pendientesMock).toHaveBeenCalledTimes(2);
    expect(panelPendientes?.textContent).toContain('Ana Torres');
  });

  it('muestra estado vacío cuando no hay reservas pendientes de revisión', async () => {
    pendientesMock.mockReturnValueOnce(of({ total: 0, reservas: [], consultadoEn: '2026-12-14T10:00:00-05:00' }));

    const harness = await RouterTestingHarness.create('/admin/dashboard');
    const panelPendientes = harness.routeNativeElement!.querySelector('section[aria-labelledby="pendientes-titulo"]');

    expect(panelPendientes?.textContent).toContain('No hay reservas pendientes de revisión.');
  });

  it('mantiene visibles los demás indicadores cuando ingresos por mes falla y permite reintentar', async () => {
    ingresosPorMesMock.mockReturnValueOnce(throwError(() => new Error('fallo de red')));

    const harness = await RouterTestingHarness.create('/admin/dashboard');
    const elemento = harness.routeNativeElement!;
    const panelIngresosMes = elemento.querySelector('article[aria-labelledby="ingresos-mes-titulo"]');

    expect(panelIngresosMes?.textContent).toContain('No pudimos cargar este indicador. Vuelve a intentarlo.');
    expect(elemento.textContent).toContain('3,200.00');
    expect(elemento.textContent).toContain('Cusco');

    const botonReintentar = panelIngresosMes?.querySelector<HTMLButtonElement>('button');
    botonReintentar?.click();
    harness.detectChanges();

    expect(ingresosPorMesMock).toHaveBeenCalledTimes(2);
    expect(panelIngresosMes?.querySelector('vp-dashboard-grafico svg')).not.toBeNull();
  });

  it('mantiene visibles los demás indicadores cuando ingresos falla y permite reintentar', async () => {
    ingresosMock.mockReturnValueOnce(throwError(() => new Error('fallo de red')));

    const harness = await RouterTestingHarness.create('/admin/dashboard');
    const elemento = harness.routeNativeElement!;

    expect(elemento.textContent).toContain('No pudimos cargar este indicador. Vuelve a intentarlo.');
    expect(elemento.textContent).toContain('560.00');
    expect(elemento.textContent).toContain('Cusco');

    const botonReintentar = elemento.querySelector<HTMLButtonElement>('.income-card button');
    botonReintentar?.click();
    harness.detectChanges();

    expect(ingresosMock).toHaveBeenCalledTimes(2);
    expect(elemento.textContent).toContain('3,200.00');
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

    const textoRanking =
      harness.routeNativeElement?.querySelector('article[aria-labelledby="paquetes-ranking-titulo"]')?.textContent ?? '';
    expect(textoRanking).toContain('Tour Noviembre');
    expect(textoRanking).not.toContain('Machu Picchu Clásico');
  });
});
