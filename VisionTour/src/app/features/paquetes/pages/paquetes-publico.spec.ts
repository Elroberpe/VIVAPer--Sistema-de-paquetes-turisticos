import { afterEach, beforeEach, describe, expect, it } from 'vitest';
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

  it('abre sin fecha elegida y permite volver a Seleccione Fecha sin reservar', async () => {
    sesionActual = { usuarioId: '7', nombre: 'Luis', correo: 'luis@example.test', rol: 'Cliente', expiraEn: Date.now() + 900000 };
    await TestBed.inject(AuthSessionService).restaurar();
    harness = await RouterTestingHarness.create('/paquetes/10');
    http.expectOne('/api/public/paquetes/10').flush(detallePublico); await renderizar();
    const contenido = harness.routeNativeElement!;
    expect(contenido.querySelector('#reserva-salida')?.textContent).toContain('Seleccione Fecha');
    expect(contenido.querySelector<HTMLButtonElement>('.booking-button')!.disabled).toBe(true);
    contenido.querySelector<HTMLButtonElement>('[data-salida-id="20"]')!.click(); await renderizar();
    expect(contenido.querySelector<HTMLButtonElement>('.booking-button')!.disabled).toBe(false);
    contenido.querySelector<HTMLButtonElement>('.departure-option')!.click(); await renderizar();
    expect(contenido.querySelector('#reserva-salida')?.textContent).toContain('Seleccione Fecha');
    expect(contenido.querySelector<HTMLButtonElement>('.booking-button')!.disabled).toBe(true);
    http.expectNone('/api/reservas');
  });

  it('consulta catálogo público con filtros y paginación real sin enviar JWT', async () => {
    harness = await RouterTestingHarness.create('/paquetes?buscar=machu&destinoId=1&precioMin=200&precioMax=900&pagina=2&favoritos=1');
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
    expect(reqPaquetes.request.params.has('favoritos')).toBe(false);
    expect(harness.routeNativeElement!.querySelector('.favorite-button')).toBeNull();
    expect(harness.routeNativeElement!.querySelector('h1')?.textContent).toBe('El Perú, a tu manera.');
    expect(harness.routeNativeElement!.textContent).toContain('Machu Picchu Clásico');
  });

  it('espera a aplicar los filtros, vuelve a la primera página y permite limpiarlos', async () => {
    harness = await RouterTestingHarness.create('/paquetes?precioMin=200&pagina=2');
    http.expectOne('/api/public/destinos').flush([{ idDestino: 1, nombre: 'Cusco', estado: true }]);
    http.expectOne(r => r.url === '/api/public/paquetes').flush({ ...paginaCatalogo, page: 1 });
    await renderizar();
    const contenido = harness.routeNativeElement!;
    const minimo = contenido.querySelector<HTMLInputElement>('#filtro-precio-min')!;
    const maximo = contenido.querySelector<HTMLInputElement>('#filtro-precio-max')!;
    const destino = contenido.querySelector<HTMLSelectElement>('#filtro-destino')!;
    expect(minimo.value).toBe('200');
    destino.value = '1'; destino.dispatchEvent(new Event('change', { bubbles: true }));
    minimo.value = '100'; minimo.dispatchEvent(new Event('input', { bubbles: true }));
    maximo.value = '800'; maximo.dispatchEvent(new Event('input', { bubbles: true }));
    await renderizar();
    http.expectNone(r => r.url === '/api/public/paquetes');
    contenido.querySelector('form')!.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
    await renderizar();
    const consulta = http.expectOne(r => r.url === '/api/public/paquetes');
    expect(consulta.request.params.get('destinoId')).toBe('1');
    expect(consulta.request.params.get('precioMin')).toBe('100');
    expect(consulta.request.params.get('precioMax')).toBe('800');
    expect(consulta.request.params.get('page')).toBe('0');
    consulta.flush(paginaCatalogo); await renderizar();
    contenido.querySelector<HTMLButtonElement>('.filter-actions button[type="button"]')!.click();
    await renderizar();
    const sinFiltros = http.expectOne(r => r.url === '/api/public/paquetes');
    expect(sinFiltros.request.params.has('destinoId')).toBe(false);
    expect(sinFiltros.request.params.has('precioMin')).toBe(false);
    expect(sinFiltros.request.params.has('precioMax')).toBe(false);
    sinFiltros.flush(paginaCatalogo); await renderizar();
    expect(minimo.value).toBe(''); expect(maximo.value).toBe(''); expect(destino.value).toBe('');
    minimo.value = '300'; minimo.dispatchEvent(new Event('input', { bubbles: true }));
    contenido.querySelector<HTMLButtonElement>('.filter-actions button[type="button"]')!.click();
    await renderizar();
    expect(minimo.value).toBe('');
    http.expectNone(r => r.url === '/api/public/paquetes');
  });

  it('muestra fecha, cupos y estado en cada opción e invita a iniciar sesión al visitante', async () => {
    harness = await RouterTestingHarness.create('/paquetes/10?salidaId=20');
    const req = http.expectOne('/api/public/paquetes/10');
    expect(req.request.headers.has('Authorization')).toBe(false);
    req.flush(detallePublico);
    await renderizar();

    const opciones = Array.from(harness.routeNativeElement!.querySelectorAll<HTMLButtonElement>('[data-salida-id]'));
    expect(opciones.map(o => o.querySelector('.departure-status')?.textContent)).toEqual(['Disponible', 'Agotado', 'Reservas cerradas']);
    expect(opciones.map(o => o.querySelector('small')?.textContent)).toEqual(['6 cupos', '0 cupos', '4 cupos']);
    expect(opciones.map(o => o.disabled)).toEqual([false, true, true]);
    expect(harness.routeNativeElement!.textContent).toContain('Iniciar sesión para reservar');
  });

  it('alterna itinerario y servicios con clic y teclado sin perder la salida elegida ni consultar otra vez', async () => {
    harness = await RouterTestingHarness.create('/paquetes/10?salidaId=20');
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
    expect(contenido.querySelectorAll('.detail-tabs button')).toHaveLength(2);
    expect(contenido.querySelector('.detail-tabs button')).toBe(tabItinerario);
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
    await renderizar(); expect(itinerario.hidden).toBe(false); expect(document.activeElement).toBe(tabItinerario);
    expect(vista.salidaSeleccionadaId()).toBe(salida);
    expect(contenido.querySelector('#detalle-panel-salidas')).toBeNull();
    http.expectNone('/api/public/paquetes/10');
  });

  it('selecciona una salida desde la tarjeta y conserva la elección al cambiar de pestaña', async () => {
    const disponible = { ...detallePublico.salidas[0], id: 23, cuposDisponibles: 1 };
    harness = await RouterTestingHarness.create('/paquetes/10?salidaId=20');
    http.expectOne('/api/public/paquetes/10').flush({ ...detallePublico, salidas: [...detallePublico.salidas, disponible] });
    await renderizar();
    const contenido = harness.routeNativeElement!;
    const selector = contenido.querySelector<HTMLElement>('.departure-picker')!;
    expect(selector.querySelector('[data-salida-id="23"] small')?.textContent).toContain('1 cupo');
    harness.routeNativeElement!.querySelector<HTMLButtonElement>('[data-salida-id="23"]')!.click(); await renderizar();
    const vista = harness.routeDebugElement!.query(By.directive(Detalle)).componentInstance as Detalle;
    expect(vista.salidaSeleccionadaId()).toBe(23); expect(selector.querySelector('[data-salida-id="23"]')?.getAttribute('aria-pressed')).toBe('true');
    contenido.querySelector<HTMLButtonElement>('#detalle-tab-servicios')!.click(); await renderizar();
    expect(vista.salidaSeleccionadaId()).toBe(23); http.expectNone('/api/public/paquetes/10');
  });

  it('informa cuando el paquete no tiene salidas', async () => {
    harness = await RouterTestingHarness.create('/paquetes/10?salidaId=20');
    http.expectOne('/api/public/paquetes/10').flush({ ...detallePublico, salidas: [] }); await renderizar();
    expect(harness.routeNativeElement!.querySelector('.departure-empty')?.textContent).toBe('Sin disponibilidad');
    expect(harness.routeNativeElement!.querySelector('.booking-notice')?.textContent).toContain('no hay disponibilidad');
    expect(harness.routeNativeElement!.querySelector('.booking-button')).toBeNull();
  });

  it('muestra cantidad y total y lleva al pago con la salida y personas seleccionadas sin crear la reserva', async () => {
    sesionActual = { usuarioId: '7', nombre: 'Luis Viajero', correo: 'luis@example.test', rol: 'Cliente', expiraEn: Date.now() + 900000 };
    await TestBed.inject(AuthSessionService).restaurar();

    harness = await RouterTestingHarness.create('/paquetes/10?salidaId=20');
    http.expectOne('/api/public/paquetes/10').flush(detallePublico);
    await renderizar();

    const vista = harness.routeDebugElement!.query(By.directive(Detalle)).componentInstance as Detalle;
    const tarjeta = harness.routeNativeElement!.querySelector('.booking-panel')!;
    const cantidad = tarjeta.querySelector<HTMLInputElement>('#reserva-personas')!;
    expect(cantidad.type).toBe('number'); expect(cantidad.min).toBe('1'); expect(cantidad.max).toBe('6'); expect(cantidad.step).toBe('1');
    cantidad.value = '2'; cantidad.dispatchEvent(new Event('input', { bubbles: true })); await renderizar();
    expect(vista.totalCalculado()).toBe(800);
    expect(tarjeta.querySelector('input[type="file"]')).toBeNull();
    expect(tarjeta.querySelector('[data-salida-id="20"]')?.getAttribute('aria-pressed')).toBe('true');
    expect(tarjeta.textContent).not.toMatch(/Pago fuera del sistema|Método de pago utilizado|Comprobante de pago|Confirmar y enviar comprobante/);
    const reservar = tarjeta.querySelector<HTMLButtonElement>('.booking-button')!;
    expect(reservar.textContent).toContain('Reservar ahora'); expect(reservar.disabled).toBe(false);
    reservar.click(); await renderizar();
    expect(TestBed.inject(Router).url).toBe('/paquetes/10/reservar?salidaId=20&personas=2');
    http.expectOne('/api/public/paquetes/10').flush(detallePublico);
    await renderizar();
    http.expectNone('/api/reservas');
  });

  it.each([0, -1, 1.5, 7, null])('rechaza una cantidad inválida (%s) y no permite continuar', async valor => {
    sesionActual = { usuarioId: '7', nombre: 'Luis Viajero', correo: 'luis@example.test', rol: 'Cliente', expiraEn: Date.now() + 900000 };
    await TestBed.inject(AuthSessionService).restaurar();
    harness = await RouterTestingHarness.create('/paquetes/10?salidaId=20');
    http.expectOne('/api/public/paquetes/10').flush(detallePublico);
    await renderizar();
    const vista = harness.routeDebugElement!.query(By.directive(Detalle)).componentInstance as Detalle;
    const cantidad = harness.routeNativeElement!.querySelector<HTMLInputElement>('#reserva-personas')!;
    cantidad.value = valor === null ? '' : String(valor); cantidad.dispatchEvent(new Event('input', { bubbles: true }));
    cantidad.dispatchEvent(new Event('blur')); await renderizar();
    expect(vista.form.controls.cantidadPersonas.invalid).toBe(true);
    expect(harness.routeNativeElement!.querySelector('#reserva-personas-error')?.textContent).toContain('entre 1 y 6');
    expect(harness.routeNativeElement!.querySelector<HTMLButtonElement>('.booking-button')!.disabled).toBe(true);
    if (valor === null) expect(vista.totalCalculado()).toBe(0);
    http.expectNone('/api/reservas');
  });

  it('ajusta la cantidad y su máximo al cambiar a una salida con menos cupos', async () => {
    sesionActual = { usuarioId: '7', nombre: 'Luis Viajero', correo: 'luis@example.test', rol: 'Cliente', expiraEn: Date.now() + 900000 };
    await TestBed.inject(AuthSessionService).restaurar();
    const salida = { ...detallePublico.salidas[0], id: 23, cuposDisponibles: 2 };
    harness = await RouterTestingHarness.create('/paquetes/10?salidaId=20');
    http.expectOne('/api/public/paquetes/10').flush({ ...detallePublico, salidas: [...detallePublico.salidas, salida] });
    await renderizar();
    const vista = harness.routeDebugElement!.query(By.directive(Detalle)).componentInstance as Detalle;
    vista.form.controls.cantidadPersonas.setValue(6); await renderizar();
    vista.seleccionarSalida(salida); await renderizar();
    expect(vista.form.controls.cantidadPersonas.value).toBe(2); expect(vista.totalCalculado()).toBe(800);
    expect(harness.routeNativeElement!.querySelector<HTMLInputElement>('#reserva-personas')!.max).toBe('2');
    http.expectNone('/api/reservas');
  });

  it('restaura la salida y cantidad al volver desde la página de pago', async () => {
    const segundaSalida = { ...detallePublico.salidas[0], id: 23 };
    harness = await RouterTestingHarness.create('/paquetes/10?salidaId=23&personas=3');
    http.expectOne('/api/public/paquetes/10').flush({ ...detallePublico, salidas: [...detallePublico.salidas, segundaSalida] });
    await renderizar();
    const vista = harness.routeDebugElement!.query(By.directive(Detalle)).componentInstance as Detalle;
    expect(vista.salidaSeleccionadaId()).toBe(23);
    expect(harness.routeNativeElement!.querySelector('[data-salida-id="23"]')?.getAttribute('aria-pressed')).toBe('true');
    expect(vista.form.controls.cantidadPersonas.value).toBe(3);
    expect(vista.totalCalculado()).toBe(1200);
  });

  it('ajusta los cupos desde el selector y continúa al pago con la fecha elegida', async () => {
    sesionActual = { usuarioId: '7', nombre: 'Luis', correo: 'luis@example.test', rol: 'Cliente', expiraEn: Date.now() + 900000 };
    await TestBed.inject(AuthSessionService).restaurar();
    const segundaSalida = { ...detallePublico.salidas[0], id: 23, cuposDisponibles: 2 };
    const paquete = { ...detallePublico, salidas: [...detallePublico.salidas, segundaSalida] };
    harness = await RouterTestingHarness.create('/paquetes/10?salidaId=20');
    http.expectOne('/api/public/paquetes/10').flush(paquete); await renderizar();
    const vista = harness.routeDebugElement!.query(By.directive(Detalle)).componentInstance as Detalle;
    const selector = harness.routeNativeElement!.querySelector<HTMLElement>('.departure-picker')!;
    expect(Array.from(selector.querySelectorAll<HTMLButtonElement>('[data-salida-id]')).map(o => o.disabled)).toEqual([false, true, true, false]);
    vista.form.controls.cantidadPersonas.setValue(6); await renderizar();
    harness.routeNativeElement!.querySelector<HTMLButtonElement>('[data-salida-id="23"]')!.click(); await renderizar();
    expect(vista.salidaSeleccionadaId()).toBe(23);
    expect(vista.form.controls.cantidadPersonas.value).toBe(2);
    expect(harness.routeNativeElement!.querySelector<HTMLInputElement>('#reserva-personas')!.max).toBe('2');
    vista.seleccionarSalidaPorId('21'); expect(vista.salidaSeleccionadaId()).toBe(23);
    harness.routeNativeElement!.querySelector<HTMLButtonElement>('.booking-button')!.click(); await renderizar();
    expect(TestBed.inject(Router).url).toBe('/paquetes/10/reservar?salidaId=23&personas=2');
    http.expectOne('/api/public/paquetes/10').flush(paquete); await renderizar();
    http.expectNone('/api/reservas');
  });
});
