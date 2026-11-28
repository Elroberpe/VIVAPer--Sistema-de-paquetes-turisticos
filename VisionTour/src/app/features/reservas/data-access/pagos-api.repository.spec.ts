import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { PagosApiRepository } from './pagos-api.repository';

describe('Contrato HTTP de PagosApiRepository', () => {
  let repo: PagosApiRepository;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), PagosApiRepository]
    });
    repo = TestBed.inject(PagosApiRepository);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('obtiene comprobante como Blob con o sin numeroVersion', () => {
    repo.obtenerComprobanteBlob(51).subscribe();
    const sinVersion = http.expectOne(r => r.url === '/api/reservas/51/comprobante');
    expect(sinVersion.request.responseType).toBe('blob');
    expect(sinVersion.request.params.has('numeroVersion')).toBe(false);
    sinVersion.flush(new Blob(['img'], { type: 'image/png' }));

    repo.obtenerComprobanteBlob(51, 1).subscribe();
    const conVersion = http.expectOne(r => r.url === '/api/reservas/51/comprobante');
    expect(conVersion.request.params.get('numeroVersion')).toBe('1');
    conVersion.flush(new Blob(['img'], { type: 'image/png' }));
  });

  it('reenvía comprobante por PUT multipart y ejecuta aprobar, observar y resolver por PATCH', () => {
    const archivo = new File(['nuevo'], 'plin.webp', { type: 'image/webp' });
    repo.reenviarComprobante(51, 'PLIN', archivo).subscribe();
    const put = http.expectOne('/api/reservas/51/comprobante');
    expect(put.request.method).toBe('PUT');
    const form = put.request.body as FormData;
    expect(form.get('metodoPago')).toBe('PLIN');
    expect(form.get('comprobante')).toBe(archivo);
    put.flush({});

    repo.aprobar(51, {
      numeroVersion: 1,
      movimiento: { cuentaReceptora: 'BCP_01', referenciaOperacion: '009821', importeVerificado: 800 }
    }).subscribe();
    const aprobar = http.expectOne('/api/reservas/51/aprobar');
    expect(aprobar.request.method).toBe('PATCH');
    aprobar.flush({});

    repo.observar(51, { motivo: 'Comprobante borroso', requiereRevisionManual: false, numeroVersion: 1 }).subscribe();
    const observar = http.expectOne('/api/reservas/51/observar');
    expect(observar.request.method).toBe('PATCH');
    observar.flush({});

    repo.resolver(51, { decision: 'CANCELAR_SIN_ABONO', numeroVersion: 2, motivo: 'Sin abono', movimiento: null }).subscribe();
    const resolver = http.expectOne('/api/reservas/51/resolver');
    expect(resolver.request.method).toBe('PATCH');
    expect(resolver.request.body.decision).toBe('CANCELAR_SIN_ABONO');
    resolver.flush({});
  });
});
