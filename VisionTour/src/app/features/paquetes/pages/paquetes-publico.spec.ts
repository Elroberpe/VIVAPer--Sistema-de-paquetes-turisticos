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
import { CANAL_OFICIAL_AGENCIA } from '../../reservas/models/reserva';
import { PaqueteDetallePublicoResponse, PaquetesPaginaResponse } from '../models/paquete-api';
import { Catalogo } from './catalogo';
import { Detalle } from './detalle';

const paginaCatalogo: PaquetesPaginaResponse = {
  content: [
    {
      id: 10,
      nombre: 'Machu Picchu Clásico',
      subtitulo: 'Maravilla inca',
      destino: 'Cusco',
      precio: 799,
      duracionDias: 2,
      duracionNoches: 1,
      imagenPrincipal: '/api/paquetes/10/imagen',
      estado: 'PUBLICADO'
    }
  ],
  page: 0,
  size: 9,
  totalElements: 12,
  totalPages: 2
};

const detallePublico: PaqueteDetallePublicoResponse = {
  id: 10,
  destino: 'Cusco',
  nombre: 'Machu Picchu Clásico',
  subtitulo: 'Maravilla inca',
  descripcion: 'Tour guiado de dos días.',
  precio: 400,
  duracionDias: 2,
  duracionNoches: 1,
  imagenPrincipal: '/api/paquetes/10/imagen',
  estado: 'PUBLICADO',
  servicios: [{ id: 1, nombre: 'Transporte' }, { id: 2, nombre: 'Alojamiento' }],
  itinerario: [
    { numeroDia: 1, descripcion: 'Traslado al valle' },
    { numeroDia: 2, descripcion: 'Ciudadela inca' }
  ],
  salidas: [
    { id: 20, fechaSalida: '2026-12-28', fechaRetorno: '2026-12-29', cuposTotales: 15, cuposDisponibles: 6, estado: 'DISPONIBLE', permiteReservar: true },
    { id: 21, fechaSalida: '2026-12-20', fechaRetorno: '2026-12-21', cuposTotales: 10, cuposDisponibles: 0, estado: 'DISPONIBLE', permiteReservar: false },
    { id: 22, fechaSalida: '2026-11-29', fechaRetorno: '2026-11-30', cuposTotales: 10, cuposDisponibles: 4, estado: 'DISPONIBLE', permiteReservar: false }
  ]
};

describe('Módulo público de Paquetes y Reserva', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;
  let sesionActual: SesionAdmin | null = null;

  beforeEach(() => {
    sesionActual = null;
    TestBed.configureTestingModule({
      providers: [
        ...appConfig.providers,
        provideHttpClientTesting(),
        {
          provide: AuthRepository,
          useValue: {
            obtenerSesion: () => of(sesionActual),
            iniciarSesion: () => of(sesionActual!),
            obtenerAccessToken: () => (sesionActual ? 'jwt-cliente' : null)
          }
        }
      ]
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  async function renderizar() {
    await harness.fixture.whenStable();
    harness.detectChanges();
  }

  it('consulta catálogo público con filtros y paginación real sin enviar JWT', async () => {
    harness = await RouterTestingHarness.create('/paquetes?buscar=machu&destinoId=1&precioMin=200&precioMax=900&pagina=2');
    const reqDestinos = http.match('/api/public/destinos');
    reqDestinos.forEach(r => r.flush([{ idDestino: 1, nombre: 'Cusco', ubicacion: 'Cusco', subtitulo: 'Andes', descripcion: 'D', imagenUrl: null, estado: true }]));

    const reqPaquetes = http.expectOne(r => r.url === '/api/public/paquetes');
    expect(reqPaquetes.request.headers.has('Authorization')).toBe(false);
    expect(reqPaquetes.request.params.get('buscar')).toBe('machu');
    expect(reqPaquetes.request.params.get('destinoId')).toBe('1');
    expect(reqPaquetes.request.params.get('precioMin')).toBe('200');
    expect(reqPaquetes.request.params.get('precioMax')).toBe('900');
    expect(reqPaquetes.request.params.get('page')).toBe('1');
    reqPaquetes.flush({ ...paginaCatalogo, page: 1 });
    await renderizar();

    const comp = harness.routeDebugElement!.query(By.directive(Catalogo)).componentInstance as Catalogo;
    expect(comp.resultados()).toHaveLength(1);
    expect(harness.routeNativeElement!.textContent).toContain('Machu Picchu Clásico');
  });

  it('muestra badges exactos de salida (Disponible, Agotado prioritario, Reservas cerradas) e invita a iniciar sesión al visitante', async () => {
    harness = await RouterTestingHarness.create('/paquetes/10');
    const req = http.expectOne('/api/public/paquetes/10');
    expect(req.request.headers.has('Authorization')).toBe(false);
    req.flush(detallePublico);
    await renderizar();

    const badges = Array.from(harness.routeNativeElement!.querySelectorAll('.salida-badge')).map(el => el.textContent?.trim());
    expect(badges).toEqual(['Disponible', 'Agotado', 'Reservas cerradas']);
    expect(harness.routeNativeElement!.textContent).toContain('Iniciar sesión para reservar');
  });

  it('alterna itinerario y servicios con clic y teclado sin cambiar la salida ni consultar otra vez', async () => {
    harness = await RouterTestingHarness.create('/paquetes/10');
    http.expectOne('/api/public/paquetes/10').flush(detallePublico);
    await renderizar();
    const vista = harness.routeDebugElement!.query(By.directive(Detalle)).componentInstance as Detalle;
    const contenido = harness.routeNativeElement!;
    const itinerario = contenido.querySelector<HTMLElement>('#detalle-panel-itinerario')!;
    const servicios = contenido.querySelector<HTMLElement>('#detalle-panel-servicios')!;
    const tabItinerario = contenido.querySelector<HTMLButtonElement>('#detalle-tab-itinerario')!;
    const tabServicios = contenido.querySelector<HTMLButtonElement>('#detalle-tab-servicios')!;
    const salida = vista.salidaSeleccionadaId();
    expect(itinerario.hidden).toBe(false); expect(servicios.hidden).toBe(true);
    expect(itinerario.textContent).toContain('Traslado al valle');
    tabServicios.click(); await renderizar();
    expect(itinerario.hidden).toBe(true); expect(servicios.hidden).toBe(false);
    expect(servicios.textContent).toContain('Transporte'); expect(servicios.textContent).toContain('Alojamiento');
    expect(tabServicios.getAttribute('aria-selected')).toBe('true'); expect(tabItinerario.tabIndex).toBe(-1);
    tabServicios.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowLeft', bubbles: true, cancelable: true }));
    await renderizar(); expect(itinerario.hidden).toBe(false); expect(document.activeElement).toBe(tabItinerario);
    tabItinerario.dispatchEvent(new KeyboardEvent('keydown', { key: 'End', bubbles: true, cancelable: true }));
    await renderizar(); expect(servicios.hidden).toBe(false); expect(document.activeElement).toBe(tabServicios);
    tabServicios.dispatchEvent(new KeyboardEvent('keydown', { key: 'Home', bubbles: true, cancelable: true }));
    await renderizar(); expect(itinerario.hidden).toBe(false);
    expect(vista.salidaSeleccionadaId()).toBe(salida);
    expect(contenido.querySelectorAll('.salida-item')).toHaveLength(3);
    http.expectNone('/api/public/paquetes/10');
  });

  it('permite reservar como CLIENTE, valida comprobante y navega a /mis-reservas/:id al recibir 201', async () => {
    sesionActual = { usuarioId: '7', nombre: 'Luis Viajero', correo: 'luis@example.test', rol: 'Cliente', expiraEn: Date.now() + 900000 };
    await TestBed.inject(AuthSessionService).restaurar();

    harness = await RouterTestingHarness.create('/paquetes/10');
    http.expectOne('/api/public/paquetes/10').flush(detallePublico);
    await renderizar();

    const vista = harness.routeDebugElement!.query(By.directive(Detalle)).componentInstance as Detalle;
    vista.form.patchValue({ cantidadPersonas: 2, metodoPago: 'YAPE' });
    expect(vista.totalCalculado()).toBe(800);

    // Rechaza archivo inválido sin enviar POST.
    vista.comprobante.set(new File(['x'], 'doc.pdf', { type: 'application/pdf' }));
    await vista.enviarReserva();
    expect(vista.errorComprobante()).toContain('JPG, PNG o WEBP');
    http.expectNone('/api/reservas');

    // Envía reserva válida y navega a /mis-reservas/51.
    vista.comprobante.set(new File(['img'], 'yape.png', { type: 'image/png' }));
    const envio = vista.enviarReserva();
    const post = http.expectOne('/api/reservas');
    expect(post.request.method).toBe('POST');
    expect(post.request.headers.get('Authorization')).toBe('Bearer jwt-cliente');
    post.flush({ id: 51 }, { status: 201, statusText: 'Created' });
    await envio;

    // Al navegar a /mis-reservas/51, la nueva vista consulta detalle y comprobante.
    await vi.waitFor(() => {
      expect(TestBed.inject(Router).url).toBe('/mis-reservas/51');
    });
    http.match(r => r.url.startsWith('/api/reservas/51')).forEach(r =>
      r.request.responseType === 'blob' ? r.flush(new Blob(['img'])) : r.flush({ id: 51, paqueteNombre: 'Machu Picchu Clásico', fechaSalida: '2026-12-28', cantidadPersonas: 2, precioUnitario: 400, precioTotal: 800, estadoReserva: 'PENDIENTE', estadoPago: 'EN_REVISION', metodoPago: 'YAPE', numeroVersion: 1, fechaReserva: '2026-12-25T09:00:00', fechaVencimientoCorreccion: null, reenvioUtilizado: false, motivoObservacion: null, requiereRevisionManual: false, permiteReenvio: false, resultadoCierre: null, detalleAdministrativo: null, salidaId: 20 })
    );
  });

  it('muestra alerta con CANAL_OFICIAL_AGENCIA ante 409 PRECIO_CAMBIADO sin pedir pagar de nuevo', async () => {
    sesionActual = { usuarioId: '7', nombre: 'Luis Viajero', correo: 'luis@example.test', rol: 'Cliente', expiraEn: Date.now() + 900000 };
    await TestBed.inject(AuthSessionService).restaurar();

    harness = await RouterTestingHarness.create('/paquetes/10');
    http.expectOne('/api/public/paquetes/10').flush(detallePublico);
    await renderizar();

    const vista = harness.routeDebugElement!.query(By.directive(Detalle)).componentInstance as Detalle;
    vista.comprobante.set(new File(['img'], 'yape.png', { type: 'image/png' }));
    const envio = vista.enviarReserva();

    http.expectOne('/api/reservas').flush(
      { codigo: 'PRECIO_CAMBIADO', mensaje: 'El precio actual es S/ 450.00.' },
      { status: 409, statusText: 'Conflict' }
    );
    await envio;
    http.expectOne('/api/public/paquetes/10').flush({ ...detallePublico, precio: 450 });
    await renderizar();

    expect(vista.conflictoConPago()).toBe(true);
    expect(harness.routeNativeElement!.textContent).toContain(CANAL_OFICIAL_AGENCIA.email);
    expect(harness.routeNativeElement!.textContent).toContain('no vuelvas a pagar');
  });
});
