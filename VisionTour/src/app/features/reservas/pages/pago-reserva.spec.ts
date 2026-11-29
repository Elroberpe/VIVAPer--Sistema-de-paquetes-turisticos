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
import { PaqueteDetallePublicoResponse } from '../../paquetes/models/paquete-api';
import { ReservaDetalleResponse } from '../models/reserva';
import { PagoReserva } from './pago-reserva';

const paquete: PaqueteDetallePublicoResponse = {
  id: 10, nombre: 'Machu Picchu Clásico', destino: 'Cusco', subtitulo: 'Historia viva', descripcion: 'Visita guiada.',
  precio: 400, duracionDias: 2, duracionNoches: 1, imagenPrincipal: '/api/paquetes/10/imagen', estado: 'PUBLICADO',
  servicios: [], itinerario: [],
  salidas: [
    { id: 20, fechaSalida: '2026-12-28', fechaRetorno: '2026-12-29', cuposTotales: 15, cuposDisponibles: 6, estado: 'DISPONIBLE', permiteReservar: true },
    { id: 21, fechaSalida: '2026-12-20', fechaRetorno: '2026-12-21', cuposTotales: 10, cuposDisponibles: 0, estado: 'DISPONIBLE', permiteReservar: false }
  ]
};
const reserva: ReservaDetalleResponse = {
  paqueteSubtitulo: null, duracionDias: 3, duracionNoches: 2, fechaRetorno: '2026-12-30', fechaEnvioComprobante: '2026-11-28T10:00:00', servicios: [], itinerario: [],
  id: 51, paqueteNombre: paquete.nombre, paqueteImagen: null, destinoNombre: null, destinoUbicacion: null, fechaSalida: '2026-12-28', cantidadPersonas: 2, precioTotal: 800,
  estadoReserva: 'PENDIENTE', estadoPago: 'EN_REVISION', fechaReserva: '2026-11-28T10:00:00', requiereRevisionManual: false,
  salidaId: 20, precioUnitario: 400, metodoPago: 'YAPE', numeroVersion: 1, fechaVencimientoCorreccion: null,
  reenvioUtilizado: false, motivoObservacion: null, permiteReenvio: false, resultadoCierre: null, detalleAdministrativo: null
};

describe('Página de pago y creación de reserva', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;
  let sesion: SesionAdmin | null;

  beforeEach(() => {
    sesion = { usuarioId: '7', nombre: 'Luis', correo: 'luis@example.test', rol: 'Cliente', expiraEn: Date.now() + 900000 };
    if (!URL.createObjectURL) Object.defineProperty(URL, 'createObjectURL', { value: () => '', writable: true });
    if (!URL.revokeObjectURL) Object.defineProperty(URL, 'revokeObjectURL', { value: () => {}, writable: true });
    vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:comprobante');
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {});
    TestBed.configureTestingModule({ providers: [
      ...appConfig.providers, provideHttpClientTesting(),
      { provide: AuthRepository, useValue: { obtenerSesion: () => of(sesion), obtenerAccessToken: () => sesion ? 'jwt-cliente' : null } }
    ] });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => { http.verify(); vi.restoreAllMocks(); });

  async function renderizar() { await harness.fixture.whenStable(); harness.detectChanges(); }
  function vista() { return harness.routeDebugElement!.query(By.directive(PagoReserva)).componentInstance as PagoReserva; }
  async function abrir(query = 'salidaId=20&personas=2') {
    harness = await RouterTestingHarness.create('/paquetes/10/reservar?' + query);
    const req = http.expectOne('/api/public/paquetes/10');
    expect(req.request.headers.has('Authorization')).toBe(false);
    req.flush(paquete); await renderizar();
  }
  function adjuntar(archivo = new File(['imagen'], 'pago.png', { type: 'image/png' })) {
    const input = harness.routeNativeElement!.querySelector<HTMLInputElement>('#pago-comprobante')!;
    Object.defineProperty(input, 'files', { value: [archivo], configurable: true });
    input.dispatchEvent(new Event('change', { bubbles: true })); harness.detectChanges();
    return archivo;
  }

  it('exige una sesión de cliente y conserva el destino al solicitar iniciar sesión', async () => {
    sesion = null;
    harness = await RouterTestingHarness.create('/paquetes/10/reservar?salidaId=20&personas=2');
    const url = TestBed.inject(Router).parseUrl(TestBed.inject(Router).url);
    expect(url.toString()).toContain('/iniciar-sesion');
    expect(url.queryParams['returnUrl']).toBe('/paquetes/10/reservar?salidaId=20&personas=2');
    http.expectNone('/api/public/paquetes/10');
  });

  it('reconsulta el paquete y calcula el resumen sin confiar en precios de la URL ni crear una reserva', async () => {
    await abrir('salidaId=20&personas=2&precio=1&total=2');
    expect(vista().total()).toBe(800);
    const contenido = harness.routeNativeElement!;
    expect(contenido.querySelector('.booking-summary')?.textContent).toContain(paquete.nombre);
    expect(contenido.querySelector('.summary-total')?.textContent).toContain('800.00');
    expect(contenido.querySelector('.demo-note')?.textContent).toContain('Datos de ejemplo');
    expect(contenido.querySelectorAll('input[type="radio"]')).toHaveLength(3);
    expect(contenido.querySelector('.booking-summary')?.textContent).not.toContain('Pendiente de pago');
    http.expectNone('/api/reservas');
  });

  it.each(['salidaId=20&personas=0', 'salidaId=20&personas=1.5', 'salidaId=20&personas=-1', 'salidaId=20', 'salidaId=no&personas=2'])('rechaza parámetros inválidos: %s', async query => {
    harness = await RouterTestingHarness.create('/paquetes/10/reservar?' + query); await renderizar();
    expect(harness.routeNativeElement!.querySelector('.payment-form')).toBeNull();
    http.expectNone('/api/public/paquetes/10'); http.expectNone('/api/reservas');
  });

  it.each(['salidaId=20&personas=7', 'salidaId=21&personas=1', 'salidaId=999&personas=1'])('bloquea una selección que no cumple la disponibilidad actual: %s', async query => {
    await abrir(query);
    expect(harness.routeNativeElement!.textContent).toContain('Revisa la selección');
    expect(harness.routeNativeElement!.querySelector('.payment-form')).toBeNull();
    await vista().enviarComprobante(); http.expectNone('/api/reservas');
  });

  it('cambia los datos receptores al seleccionar el método de pago', async () => {
    await abrir();
    const radios = harness.routeNativeElement!.querySelectorAll<HTMLInputElement>('input[type="radio"]');
    radios[2].click(); await renderizar();
    expect(vista().form.controls.metodoPago.value).toBe('TRANSFERENCIA');
    expect(harness.routeNativeElement!.querySelector('.payment-instructions')?.textContent).toContain('CCI');
    radios[1].click(); await renderizar();
    expect(vista().form.controls.metodoPago.value).toBe('PLIN');
    expect(harness.routeNativeElement!.querySelector('.payment-instructions')?.textContent).toContain('Número de Plin');
  });

  it('requiere un comprobante y rechaza formatos, archivos vacíos o tamaños no admitidos', async () => {
    await abrir();
    await vista().enviarComprobante(); expect(vista().errorArchivo()).toContain('Selecciona');
    adjuntar(new File(['pdf'], 'pago.pdf', { type: 'application/pdf' }));
    expect(vista().archivo()).toBeNull(); expect(vista().errorArchivo()).toContain('Solo se permiten');
    adjuntar(new File([], 'pago.png', { type: 'image/png' })); expect(vista().errorArchivo()).toContain('vacío');
    adjuntar(new File([new Uint8Array(5 * 1024 * 1024 + 1)], 'pago.png', { type: 'image/png' }));
    expect(vista().errorArchivo()).toContain('5 MiB');
    await vista().enviarComprobante(); http.expectNone('/api/reservas');
  });

  it('permite reemplazar y quitar la imagen y libera las vistas previas', async () => {
    await abrir(); adjuntar(); expect(vista().comprobanteUrl()).toBe('blob:comprobante');
    adjuntar(new File(['otra'], 'otra.webp', { type: 'image/webp' }));
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:comprobante');
    expect(vista().archivo()?.name).toBe('otra.webp');
    vista().quitarArchivo(); await renderizar();
    expect(vista().archivo()).toBeNull(); expect(vista().comprobanteUrl()).toBeNull();
    expect(harness.routeNativeElement!.querySelector<HTMLButtonElement>('button[type="submit"]')!.disabled).toBe(true);
  });

  it('acepta un comprobante arrastrado y rechaza soltar varios archivos a la vez', async () => {
    await abrir();
    const archivo = new File(['imagen'], 'arrastrado.png', { type: 'image/png' });
    const preventDefault = vi.fn();
    vista().soltarArchivo({ preventDefault, dataTransfer: { files: [archivo] } } as unknown as DragEvent);
    expect(preventDefault).toHaveBeenCalled(); expect(vista().archivo()).toBe(archivo);
    vista().soltarArchivo({ preventDefault, dataTransfer: { files: [archivo, archivo] } } as unknown as DragEvent);
    expect(vista().archivo()).toBeNull(); expect(vista().errorArchivo()).toContain('un solo comprobante');
    await vista().enviarComprobante(); http.expectNone('/api/reservas');
  });

  it('registra reserva y comprobante una sola vez y abre el detalle en revisión', async () => {
    await abrir(); const archivo = adjuntar();
    vista().form.controls.metodoPago.setValue('PLIN');
    const envio = vista().enviarComprobante();
    await vista().enviarComprobante();
    const req = http.expectOne('/api/reservas');
    expect(req.request.method).toBe('POST'); expect(req.request.headers.get('Authorization')).toBe('Bearer jwt-cliente');
    const datos = req.request.body as FormData;
    expect(datos.get('comprobante')).toBe(archivo);
    const json = await new Promise<string>((resolve, reject) => {
      const lector = new FileReader();
      lector.onload = () => resolve(String(lector.result));
      lector.onerror = () => reject(lector.error);
      lector.readAsText(datos.get('datos') as Blob);
    });
    expect(JSON.parse(json)).toEqual({ salidaId: 20, cantidadPersonas: 2, precioUnitarioConsultado: 400, metodoPago: 'PLIN' });
    req.flush({ ...reserva, metodoPago: 'PLIN' }); await envio; await renderizar();
    expect(TestBed.inject(Router).url).toBe('/mis-reservas/51');
    http.expectOne('/api/reservas/51').flush({ ...reserva, metodoPago: 'PLIN' }); await renderizar();
    http.expectOne('/api/reservas/51/comprobante').flush(new Blob(['imagen'], { type: 'image/png' })); await renderizar();
    expect(harness.routeNativeElement!.textContent).toContain('En revisión');
  });

  it('conserva el comprobante ante un conflicto y no reenvía automáticamente con otro precio', async () => {
    await abrir(); adjuntar();
    const envio = vista().enviarComprobante();
    http.expectOne('/api/reservas').flush({ codigo: 'PRECIO_CAMBIADO', mensaje: 'El precio ha cambiado.' }, { status: 409, statusText: 'Conflict' });
    await envio; await renderizar();
    expect(vista().archivo()?.name).toBe('pago.png'); expect(vista().envioBloqueado()).toBe(true);
    expect(harness.routeNativeElement!.textContent).toContain('El precio ha cambiado.');
    expect(harness.routeNativeElement!.textContent).toContain('contacta a la agencia');
    await vista().enviarComprobante(); http.expectNone('/api/reservas'); http.expectNone('/api/public/paquetes/10');
  });

  it('evita repetir una creación cuyo resultado quedó incierto por un error de conexión', async () => {
    await abrir(); adjuntar(); const envio = vista().enviarComprobante();
    http.expectOne('/api/reservas').error(new ProgressEvent('error'));
    await envio; await renderizar();
    expect(vista().envioBloqueado()).toBe(true);
    expect(harness.routeNativeElement!.querySelector('.payment-error a')?.getAttribute('href')).toBe('/mis-reservas');
    await vista().enviarComprobante(); http.expectNone('/api/reservas');
  });

  it('permite corregir un archivo rechazado por el servidor antes de volver a enviarlo', async () => {
    await abrir(); adjuntar(); const envio = vista().enviarComprobante();
    http.expectOne('/api/reservas').flush({ mensaje: 'La imagen no es válida.' }, { status: 415, statusText: 'Unsupported Media Type' });
    await envio; await renderizar();
    expect(vista().envioBloqueado()).toBe(false);
    expect(harness.routeNativeElement!.textContent).toContain('La imagen no es válida.');
    adjuntar(new File(['nueva'], 'nueva.jpg', { type: 'image/jpeg' }));
    expect(vista().archivo()?.name).toBe('nueva.jpg'); http.expectNone('/api/reservas');
  });

  it('ofrece reintentar una consulta fallida y muestra el paquete inexistente sin formulario', async () => {
    harness = await RouterTestingHarness.create('/paquetes/10/reservar?salidaId=20&personas=2');
    http.expectOne('/api/public/paquetes/10').flush({}, { status: 503, statusText: 'Service Unavailable' }); await renderizar();
    expect(harness.routeNativeElement!.textContent).toContain('No pudimos preparar');
    vista().reintentar();
    http.expectOne('/api/public/paquetes/10').flush({}, { status: 404, statusText: 'Not Found' }); await renderizar();
    expect(harness.routeNativeElement!.querySelector('.payment-form')).toBeNull();
    expect(harness.routeNativeElement!.textContent).toContain('Revisa la selección');
  });
});
