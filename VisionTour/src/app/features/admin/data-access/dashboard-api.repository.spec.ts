import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { firstValueFrom } from 'rxjs';
import { DashboardApiRepository } from './dashboard-api.repository';

describe('DashboardApiRepository', () => {
  let repo: DashboardApiRepository;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), DashboardApiRepository]
    });
    repo = TestBed.inject(DashboardApiRepository);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
  });

  it('consulta ingresos confirmados del periodo', async () => {
    const promesa = firstValueFrom(repo.ingresos({ anio: 2026, mes: 12 }));

    const req = http.expectOne('/api/admin/dashboard/ingresos-confirmados?anio=2026&mes=12');
    expect(req.request.method).toBe('GET');
    req.flush({
      anio: 2026,
      mes: 12,
      moneda: 'PEN',
      total: 3200.5,
      consultadoEn: '2026-12-15T10:00:00-05:00'
    });

    const respuesta = await promesa;
    expect(respuesta.total).toBe(3200.5);
    expect(respuesta.moneda).toBe('PEN');
  });

  it('consulta egresos por devoluciones del periodo', async () => {
    const promesa = firstValueFrom(repo.egresos({ anio: 2026, mes: 12 }));

    const req = http.expectOne('/api/admin/dashboard/egresos-devoluciones?anio=2026&mes=12');
    expect(req.request.method).toBe('GET');
    req.flush({
      anio: 2026,
      mes: 12,
      moneda: 'PEN',
      total: 560,
      consultadoEn: '2026-12-15T10:00:00-05:00'
    });

    const respuesta = await promesa;
    expect(respuesta.total).toBe(560);
  });

  it('consulta ingresos por mes conservando null en meses futuros y normalizando montos', async () => {
    const promesa = firstValueFrom(repo.ingresosPorMes(2026));

    const req = http.expectOne('/api/admin/dashboard/ingresos-por-mes?anio=2026');
    expect(req.request.method).toBe('GET');
    req.flush({
      anio: 2026,
      moneda: 'PEN',
      meses: [
        { mes: 1, total: 1500.5 },
        { mes: 2, total: '2400.00' },
        { mes: 3, total: 0 },
        { mes: 4, total: null }
      ],
      consultadoEn: '2026-03-15T10:00:00-05:00'
    });

    const respuesta = await promesa;
    expect(respuesta).toEqual({
      anio: 2026,
      moneda: 'PEN',
      consultadoEn: '2026-03-15T10:00:00-05:00',
      meses: [
        { mes: 1, total: 1500.5 },
        { mes: 2, total: 2400 },
        { mes: 3, total: 0 },
        { mes: 4, total: null }
      ]
    });
  });

  it('consulta paquetes más solicitados y mapea paqueteId al campo id', async () => {
    const promesa = firstValueFrom(repo.paquetes({ anio: 2026, mes: 12 }));

    const req = http.expectOne('/api/admin/dashboard/paquetes-mas-solicitados?anio=2026&mes=12');
    expect(req.request.method).toBe('GET');
    req.flush({
      anio: 2026,
      mes: 12,
      resultados: [
        { paqueteId: 10, nombre: 'Machu Picchu Clásico', cantidadReservas: 18 },
        { paqueteId: 12, nombre: 'Valle Sagrado', cantidadReservas: 11 }
      ],
      consultadoEn: '2026-12-14T10:00:00-05:00'
    });

    const respuesta = await promesa;
    expect(respuesta).toEqual({
      anio: 2026,
      mes: 12,
      consultadoEn: '2026-12-14T10:00:00-05:00',
      resultados: [
        { id: 10, nombre: 'Machu Picchu Clásico', cantidadReservas: 18 },
        { id: 12, nombre: 'Valle Sagrado', cantidadReservas: 11 }
      ]
    });
  });

  it('consulta destinos más solicitados y mapea destinoId al campo id', async () => {
    const promesa = firstValueFrom(repo.destinos({ anio: 2026, mes: 12 }));

    const req = http.expectOne('/api/admin/dashboard/destinos-mas-solicitados?anio=2026&mes=12');
    expect(req.request.method).toBe('GET');
    req.flush({
      anio: 2026,
      mes: 12,
      resultados: [{ destinoId: 3, nombre: 'Cusco', cantidadReservas: 29 }],
      consultadoEn: '2026-12-14T10:00:00-05:00'
    });

    const respuesta = await promesa;
    expect(respuesta.resultados).toEqual([{ id: 3, nombre: 'Cusco', cantidadReservas: 29 }]);
  });

  it('devuelve lista vacía si el servidor responde sin resultados', async () => {
    const promesa = firstValueFrom(repo.paquetes({ anio: 2026, mes: 1 }));
    http.expectOne('/api/admin/dashboard/paquetes-mas-solicitados?anio=2026&mes=1').flush({
      anio: 2026,
      mes: 1,
      resultados: null,
      consultadoEn: '2026-12-14T10:00:00-05:00'
    });

    const respuesta = await promesa;
    expect(respuesta.resultados).toEqual([]);
  });

  it('consulta reservas por mes conservando null en meses futuros y normalizando cantidades', async () => {
    const promesa = firstValueFrom(repo.reservasPorMes(2026));

    const req = http.expectOne('/api/admin/dashboard/reservas-por-mes?anio=2026');
    expect(req.request.method).toBe('GET');
    req.flush({
      anio: 2026,
      meses: [
        { mes: 1, cantidadReservas: 12 },
        { mes: 2, cantidadReservas: '8' },
        { mes: 3, cantidadReservas: 0 },
        { mes: 7, cantidadReservas: null }
      ],
      consultadoEn: '2026-06-15T10:00:00-05:00'
    });

    const respuesta = await promesa;
    expect(respuesta).toEqual({
      anio: 2026,
      consultadoEn: '2026-06-15T10:00:00-05:00',
      meses: [
        { mes: 1, cantidadReservas: 12 },
        { mes: 2, cantidadReservas: 8 },
        { mes: 3, cantidadReservas: 0 },
        { mes: 7, cantidadReservas: null }
      ]
    });
  });

  it('consulta reservas pendientes de revisión y normaliza total e importes', async () => {
    const promesa = firstValueFrom(repo.pendientes());

    const req = http.expectOne('/api/admin/dashboard/reservas-pendientes-revision');
    expect(req.request.method).toBe('GET');
    req.flush({
      total: '2',
      reservas: [
        {
          id: 104,
          cliente: 'Ana Torres',
          paquete: 'Machu Picchu Clásico',
          fechaReserva: '2026-12-10T14:30:00-05:00',
          fechaSalida: '2027-01-15',
          cantidadPersonas: 2,
          importe: '1600.00',
          estadoReserva: 'PENDIENTE',
          estadoPago: 'EN_REVISION',
          tipoRevision: 'COMPROBANTE'
        }
      ],
      consultadoEn: '2026-12-14T10:00:00-05:00'
    });

    const respuesta = await promesa;
    expect(respuesta).toEqual({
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
        }
      ]
    });
  });

  it('normaliza pendientes cuando el servidor responde con lista nula', async () => {
    const promesa = firstValueFrom(repo.pendientes());
    http.expectOne('/api/admin/dashboard/reservas-pendientes-revision').flush({
      total: null,
      reservas: null,
      consultadoEn: '2026-12-14T10:00:00-05:00'
    });

    const respuesta = await promesa;
    expect(respuesta).toEqual({
      total: 0,
      reservas: [],
      consultadoEn: '2026-12-14T10:00:00-05:00'
    });
  });
});
