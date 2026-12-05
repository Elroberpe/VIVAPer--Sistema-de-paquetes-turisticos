import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ReservasApiRepository } from './reservas-api.repository';

describe('Contrato HTTP de ReservasApiRepository', () => {
  let repo: ReservasApiRepository;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), ReservasApiRepository]
    });
    repo = TestBed.inject(ReservasApiRepository);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('crea una reserva con FormData (datos JSON Blob + comprobante)', async () => {
    const datos = { salidaId: 10, cantidadPersonas: 2, precioUnitarioConsultado: 400, metodoPago: 'YAPE' as const };
    const comprobante = new File(['abc'], 'yape.png', { type: 'image/png' });

    repo.crearReserva(datos, comprobante).subscribe();
    const req = http.expectOne('/api/reservas');
    expect(req.request.method).toBe('POST');
    const form = req.request.body as FormData;
    const blob = form.get('datos') as Blob;
    expect(blob.type).toBe('application/json');
    const texto = await new Promise<string>(resolve => {
      const reader = new FileReader();
      reader.onload = () => resolve(String(reader.result));
      reader.readAsText(blob);
    });
    expect(JSON.parse(texto)).toEqual(datos);
    expect(form.get('comprobante')).toBe(comprobante);
    req.flush({ id: 51 });
  });

  it('consulta mis-reservas, listado admin, detalle y retención', () => {
    repo.listarMisReservas(1, 10).subscribe();
    const mis = http.expectOne(r => r.url === '/api/reservas/mis-reservas');
    expect(mis.request.params.get('page')).toBe('1');
    expect(mis.request.params.get('size')).toBe('10');
    mis.flush({ content: [], page: 1, size: 10, totalElements: 0, totalPages: 0 });

    repo.listarReservasAdmin('OBSERVADA', 0, 10).subscribe();
    const admin = http.expectOne(r => r.url === '/api/reservas');
    expect(admin.request.params.get('estado')).toBe('OBSERVADA');
    admin.flush({ content: [], page: 0, size: 10, totalElements: 0, totalPages: 0 });

    repo.obtenerDetalle(51).subscribe();
    expect(http.expectOne('/api/reservas/51').request.method).toBe('GET');

    repo.retener(51, 'Posible abono parcial').subscribe();
    const retener = http.expectOne('/api/reservas/51/retener');
    expect(retener.request.method).toBe('PATCH');
    expect(retener.request.body).toEqual({ motivo: 'Posible abono parcial' });
    retener.flush({ id: 51 });
  });
});
