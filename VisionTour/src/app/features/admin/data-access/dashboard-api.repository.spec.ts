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
});
