import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { of } from 'rxjs';
import { appConfig } from '../../../app.config';
import { AuthSessionService } from '../../../core/auth/auth-session.service';
import { AuthRepository } from '../../auth/data-access/auth.repository';
import { SesionAdmin } from '../../auth/models/sesion';
import { ReservaDetalleResponse } from '../models/reserva';
import { DetalleReserva } from './detalle-reserva';

const detalleObservado: ReservaDetalleResponse = {
  paqueteSubtitulo: 'Descubre la ciudadela inca', duracionDias: 3, duracionNoches: 2, fechaRetorno: '2026-12-30', fechaEnvioComprobante: '2026-12-25T09:30:00',
  servicios: [{ id: 1, nombre: 'Transporte' }], itinerario: [{ numeroDia: 1, descripcion: 'Llegada y traslado al hotel' }],
  id: 51,
  paqueteNombre: 'Machu Picchu Clásico', paqueteImagen: null, destinoNombre: null, destinoUbicacion: null,
  fechaSalida: '2026-12-28',
  cantidadPersonas: 2,
  precioTotal: 800,
  estadoReserva: 'OBSERVADA',
  estadoPago: 'RECHAZADO',
  fechaReserva: '2026-12-25T09:00:00',
  requiereRevisionManual: false,
  salidaId: 20,
  precioUnitario: 400,
  metodoPago: 'YAPE',
  numeroVersion: 1,
  fechaVencimientoCorreccion: '2026-12-26T10:00:00',
  reenvioUtilizado: false,
  motivoObservacion: 'Comprobante ilegible, vuelve a adjuntarlo.',
  permiteReenvio: true,
  resultadoCierre: null,
  detalleAdministrativo: null
};

describe('Módulo Cliente — Mis Reservas', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;
  let sesionActual: SesionAdmin | null = null;

  beforeEach(() => {
    sesionActual = null;
    if (!URL.createObjectURL) Object.defineProperty(URL, 'createObjectURL', { value: vi.fn(() => 'blob:mock-url'), writable: true });
    if (!URL.revokeObjectURL) Object.defineProperty(URL, 'revokeObjectURL', { value: vi.fn(), writable: true });

    TestBed.configureTestingModule({
      providers: [
        ...appConfig.providers,
        provideHttpClientTesting(),
        {
          provide: AuthRepository,
          useValue: {
            obtenerSesion: () => of(sesionActual),
            obtenerAccessToken: () => (sesionActual ? 'jwt-cliente' : null)
          }
        }
      ]
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    vi.restoreAllMocks();
    http.verify();
  });

  async function renderizar() {
    await harness.fixture.whenStable();
    harness.detectChanges();
  }

  it('protege /mis-reservas con clienteGuard cuando no hay sesión CLIENTE', async () => {
    harness = await RouterTestingHarness.create('/mis-reservas');
    expect(TestBed.inject(Router).url).toContain('/iniciar-sesion');
  });

  it('lista reservas con imagen autenticada, destino y revisión manual', async () => {
    const crearUrl = vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:imagen-paquete');
    const revocarUrl = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {});
    sesionActual = { usuarioId: '7', nombre: 'Luis', correo: 'luis@example.test', rol: 'Cliente', expiraEn: Date.now() + 900000 };
    await TestBed.inject(AuthSessionService).restaurar();

    harness = await RouterTestingHarness.create('/mis-reservas');
    const req = http.expectOne(r => r.url === '/api/reservas/mis-reservas');
    req.flush({
      content: [{
        id: 51,
        paqueteNombre: 'Machu Picchu Clásico', paqueteImagen: '/api/paquetes/10/imagen', destinoNombre: 'Cusco', destinoUbicacion: 'Cusco, Perú',
        fechaSalida: '2026-12-28',
        cantidadPersonas: 2,
        precioTotal: 800,
        estadoReserva: 'OBSERVADA',
        estadoPago: 'RECHAZADO',
        fechaReserva: '2026-12-25T09:00:00',
        requiereRevisionManual: true
      }],
      page: 0,
      size: 10,
      totalElements: 1,
      totalPages: 1
    });
    await renderizar();

    const imagen = http.expectOne('/api/paquetes/10/imagen');
    expect(imagen.request.headers.get('Authorization')).toBe('Bearer jwt-cliente');
    imagen.flush(new Blob(['imagen'], { type: 'image/png' }));
    await renderizar();
    expect(crearUrl).toHaveBeenCalled();
    expect(harness.routeNativeElement!.querySelector('.booking-image img')?.getAttribute('src')).toBe('blob:imagen-paquete');
    expect(harness.routeNativeElement!.textContent).toContain('Cusco, Perú');

    expect(harness.routeNativeElement!.textContent).toContain('Machu Picchu Clásico');
    expect(harness.routeNativeElement!.textContent).toContain('Revisión manual');
    harness.fixture.destroy();
    expect(revocarUrl).toHaveBeenCalledWith('blob:imagen-paquete');
  });

  it('conserva la reserva si falla su imagen y no inventa un destino ausente', async () => {
    sesionActual = { usuarioId: '7', nombre: 'Luis', correo: 'luis@example.test', rol: 'Cliente', expiraEn: Date.now() + 900000 };
    await TestBed.inject(AuthSessionService).restaurar();
    harness = await RouterTestingHarness.create('/mis-reservas');
    http.expectOne(r => r.url === '/api/reservas/mis-reservas').flush({ content: [{ ...detalleObservado, paqueteImagen: '/api/paquetes/10/imagen' }], page: 0, size: 10, totalElements: 1, totalPages: 1 });
    await renderizar();
    http.expectOne('/api/paquetes/10/imagen').flush(null, { status: 404, statusText: 'Not Found' });
    await renderizar();
    expect(harness.routeNativeElement!.querySelector('.booking-image [role="img"]')?.getAttribute('aria-label')).toContain('no disponible');
    expect(harness.routeNativeElement!.querySelector('.booking-destination')).toBeNull();
    expect(harness.routeNativeElement!.textContent).toContain('Machu Picchu Clásico');
  });

  it('carga comprobante Blob, revoca ObjectURL al destruir y reenvía comprobante cuando permiteReenvio=true', async () => {
    const createSpy = vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:comprobante-1');
    const revokeSpy = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {});

    sesionActual = { usuarioId: '7', nombre: 'Luis', correo: 'luis@example.test', rol: 'Cliente', expiraEn: Date.now() + 900000 };
    await TestBed.inject(AuthSessionService).restaurar();

    harness = await RouterTestingHarness.create('/mis-reservas/51');
    http.expectOne('/api/reservas/51').flush(detalleObservado);
    await renderizar();

    const imgReq = http.expectOne('/api/reservas/51/comprobante');
    expect(imgReq.request.responseType).toBe('blob');
    imgReq.flush(new Blob(['img'], { type: 'image/png' }));
    await renderizar();

    expect(createSpy).toHaveBeenCalledTimes(1);
    const vista = harness.routeDebugElement!.query(By.directive(DetalleReserva)).componentInstance as DetalleReserva;
    expect(vista.comprobanteUrl()).toBe('blob:comprobante-1');
    expect(harness.routeNativeElement!.querySelector('.package-subtitle')?.textContent).toContain('Descubre la ciudadela inca');
    expect(harness.routeNativeElement!.querySelector('.services-list')?.textContent).toContain('Transporte');
    expect(harness.routeNativeElement!.querySelector('.itinerary-list')?.textContent).toContain('Llegada y traslado al hotel');
    expect(harness.routeNativeElement!.querySelector('.package-meta')?.textContent).toContain('3 días / 2 noches');
    expect(harness.routeNativeElement!.textContent).toContain('25/12/2026 09:30');
    http.expectNone(r => r.url.startsWith('/api/public/paquetes'));
    expect(harness.routeNativeElement!.textContent).toContain('Reenviar comprobante');

    vista.form.controls.metodoPago.setValue('PLIN');
    vista.nuevoArchivo.set(new File(['nuevo'], 'plin.png', { type: 'image/png' }));
    const envio = vista.enviarNuevoComprobante();
    const put = http.expectOne('/api/reservas/51/comprobante');
    expect(put.request.method).toBe('PUT');
    put.flush({
      reservaId: 51,
      estadoReserva: 'PENDIENTE',
      estadoPago: 'EN_REVISION',
      metodoPago: 'PLIN',
      numeroVersion: 2,
      fechaVencimientoCorreccion: null,
      reenvioUtilizado: true,
      requiereRevisionManual: false,
      permiteReenvio: false
    });
    await envio;

    // Recarga detalle y nuevo comprobante tras el reenvío.
    http.expectOne('/api/reservas/51').flush({
      ...detalleObservado,
      fechaEnvioComprobante: '2026-12-25T11:00:00',
      estadoReserva: 'PENDIENTE',
      estadoPago: 'EN_REVISION',
      metodoPago: 'PLIN',
      numeroVersion: 2,
      reenvioUtilizado: true,
      permiteReenvio: false,
      fechaVencimientoCorreccion: null
    });
    await renderizar();
    http.expectOne('/api/reservas/51/comprobante').flush(new Blob(['img2'], { type: 'image/png' }));
    await renderizar();

    expect(harness.routeNativeElement!.querySelector('.resubmit-box')).toBeNull();
    expect(harness.routeNativeElement!.textContent).toContain('25/12/2026 11:00');
    harness.fixture.destroy();
    expect(revokeSpy).toHaveBeenCalled();
  });

  it('muestra estados vacíos para servicios e itinerario sin consultar el paquete', async () => {
    sesionActual = { usuarioId: '7', nombre: 'Luis', correo: 'luis@example.test', rol: 'Cliente', expiraEn: Date.now() + 900000 };
    await TestBed.inject(AuthSessionService).restaurar();
    harness = await RouterTestingHarness.create('/mis-reservas/51');
    http.expectOne('/api/reservas/51').flush({ ...detalleObservado, paqueteSubtitulo: null, servicios: [], itinerario: [] });
    await renderizar();
    http.expectOne('/api/reservas/51/comprobante').flush(new Blob(['imagen'], { type: 'image/png' }));
    await renderizar();
    expect(harness.routeNativeElement!.querySelector('.package-subtitle')).toBeNull();
    expect(harness.routeNativeElement!.querySelectorAll('.section-empty')).toHaveLength(2);
    expect(harness.routeNativeElement!.querySelector('.services-list')).toBeNull();
    expect(harness.routeNativeElement!.querySelector('.itinerary-list')).toBeNull();
    http.expectNone(r => r.url.startsWith('/api/public/paquetes'));
  });

  it('muestra la devolución completada y descarga su comprobante en el detalle del cliente', async () => {
    sesionActual = { usuarioId: '7', nombre: 'Luis', correo: 'luis@example.test', rol: 'Cliente', expiraEn: Date.now() + 900000 };
    await TestBed.inject(AuthSessionService).restaurar();

    const createSpy = vi.spyOn(URL, 'createObjectURL')
      .mockReturnValueOnce('blob:pago-1')
      .mockReturnValueOnce('blob:devolucion-1');
    const revokeSpy = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);

    harness = await RouterTestingHarness.create('/mis-reservas/51');
    http.expectOne('/api/reservas/51').flush({
      ...detalleObservado,
      estadoReserva: 'CANCELADA',
      estadoPago: 'APROBADO',
      permiteReenvio: false,
      motivoObservacion: null,
      resultadoCierre: 'CON_DEVOLUCION',
      devolucion: {
        id: 9,
        estado: 'COMPLETADA',
        montoDevuelto: 560,
        metodoDevolucion: 'YAPE',
        destinoDevolucion: 'Yape 999***222',
        fechaDevolucion: '2026-12-26T12:00:00',
        tieneComprobante: true
      }
    });
    await renderizar();

    http.expectOne('/api/reservas/51/comprobante').flush(new Blob(['pago'], { type: 'image/png' }));
    // El comprobante de devolución se descarga solo al abrir el modal.
    http.expectNone('/api/reservas/51/devolucion/comprobante');
    await renderizar();

    expect(harness.routeNativeElement!.textContent).toContain('Devolución: Completada');
    const botonVer = harness.routeNativeElement!.querySelector<HTMLButtonElement>('.client-refund-trigger button');
    expect(botonVer).toBeTruthy();
    botonVer!.click();
    await renderizar();

    const devImgReq = http.expectOne('/api/reservas/51/devolucion/comprobante');
    expect(devImgReq.request.responseType).toBe('blob');
    devImgReq.flush(new Blob(['dev'], { type: 'image/png' }));
    await renderizar();

    expect(createSpy).toHaveBeenCalledTimes(2);
    expect(harness.routeNativeElement!.querySelector('dialog.devolucion-detalle-dialog')?.hasAttribute('open')).toBe(true);
    expect(harness.routeNativeElement!.querySelector('#modal-devolucion-detalle-titulo')?.textContent).toContain('Devolución');
    expect(harness.routeNativeElement!.textContent).toContain('Yape 999***222');
    // Verifica que campos internos de admin no se filtren en la vista del cliente.
    expect(harness.routeNativeElement!.textContent).not.toContain('Cuenta origen');
    expect(harness.routeNativeElement!.querySelector('.devolucion-receipt-preview')?.getAttribute('src')).toBe('blob:devolucion-1');
    harness.fixture.destroy();
    expect(revokeSpy).toHaveBeenCalledWith('blob:devolucion-1');
  });
});
