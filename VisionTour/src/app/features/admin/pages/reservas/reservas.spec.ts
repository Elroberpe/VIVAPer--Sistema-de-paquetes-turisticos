import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { RouterTestingHarness } from '@angular/router/testing';
import { of } from 'rxjs';
import { appConfig } from '../../../../app.config';
import { AuthSessionService } from '../../../../core/auth/auth-session.service';
import { AuthRepository } from '../../../auth/data-access/auth.repository';
import { SesionAdmin } from '../../../auth/models/sesion';
import { ReservaDetalleResponse, ReservasPaginaResponse } from '../../../reservas/models/reserva';
import { ReservasAdmin } from './reservas';

const clienteReserva = {
  id: 7, nombre: 'Luis', apellido: 'Viajero', usuario: 'luis', correo: 'luis@example.test', celular: '987654321', rol: 'CLIENTE', activo: true, fechaRegistro: '2026-10-15T09:00:00'
};

const paginaReservas: ReservasPaginaResponse = {
  content: [
    {
      id: 51,
      paqueteNombre: 'Machu Picchu Clásico', paqueteImagen: null, destinoNombre: null, destinoUbicacion: null,
      fechaSalida: '2026-12-28',
      cantidadPersonas: 2,
      precioTotal: 800,
      estadoReserva: 'PENDIENTE',
      estadoPago: 'EN_REVISION',
      fechaReserva: '2026-12-25T09:00:00',
      requiereRevisionManual: false
    }
  ],
  page: 0,
  size: 10,
  totalElements: 1,
  totalPages: 1
};

const detallePendiente: ReservaDetalleResponse = {
  paqueteSubtitulo: null, duracionDias: 3, duracionNoches: 2, fechaRetorno: '2026-12-30', fechaEnvioComprobante: '2026-12-25T09:00:00', servicios: [], itinerario: [],
  id: 51,
  paqueteNombre: 'Machu Picchu Clásico', paqueteImagen: null, destinoNombre: null, destinoUbicacion: null,
  fechaSalida: '2026-12-28',
  cantidadPersonas: 2,
  precioTotal: 800,
  estadoReserva: 'PENDIENTE',
  estadoPago: 'EN_REVISION',
  fechaReserva: '2026-12-25T09:00:00',
  requiereRevisionManual: false,
  salidaId: 20,
  precioUnitario: 400,
  metodoPago: 'YAPE',
  numeroVersion: 1,
  fechaVencimientoCorreccion: null,
  reenvioUtilizado: false,
  motivoObservacion: null,
  permiteReenvio: false,
  resultadoCierre: null,
  detalleAdministrativo: {
    clienteId: 7, motivoRetencion: null,
    decisiones: [],
    historialPago: {
      versiones: [{ numeroVersion: 1, metodoPago: 'YAPE', estado: 'EN_REVISION', fechaEnvio: '2026-12-25T09:00:00', revisadoPor: null, fechaRevision: null, motivoRechazo: null }],
      movimiento: null
    }
  }
};

describe('Panel Admin — Reservas y Pagos', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;
  let vista: ReservasAdmin;
  const sesionAdmin: SesionAdmin = { usuarioId: '1', nombre: 'Ana Admin', correo: 'ana@example.test', rol: 'Administrador', expiraEn: Date.now() + 900000 };

  beforeEach(() => {
    if (!URL.createObjectURL) Object.defineProperty(URL, 'createObjectURL', { value: vi.fn(() => 'blob:admin-comprobante'), writable: true });
    if (!URL.revokeObjectURL) Object.defineProperty(URL, 'revokeObjectURL', { value: vi.fn(), writable: true });

    TestBed.configureTestingModule({
      providers: [
        ...appConfig.providers,
        provideHttpClientTesting(),
        { provide: AuthRepository, useValue: { iniciarSesion: () => of(sesionAdmin), obtenerAccessToken: () => 'jwt-admin', obtenerSesion: () => of(null) } }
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

  async function abrir(ruta = '/admin/reservas', datos = paginaReservas) {
    await TestBed.inject(AuthSessionService).ingresar('ana@example.test', 'clave');
    harness = await RouterTestingHarness.create(ruta);
    vista = harness.routeDebugElement!.query(By.directive(ReservasAdmin)).componentInstance as ReservasAdmin;

    const dialog = vista.detalleModal().dialog().nativeElement;
    Object.defineProperties(dialog, {
      showModal: { value: vi.fn(() => dialog.setAttribute('open', '')) },
      close: { value: vi.fn(() => dialog.removeAttribute('open')) }
    });

    const req = http.expectOne(r => r.url === '/api/reservas');
    req.flush(datos);
    await renderizar();
    return req;
  }

  it('filtra por EstadoReserva y muestra indicador de revisión manual', async () => {
    await abrir('/admin/reservas?estado=OBSERVADA', {
      ...paginaReservas,
      content: [{ ...paginaReservas.content[0], estadoReserva: 'OBSERVADA', estadoPago: 'RECHAZADO', requiereRevisionManual: true }]
    });
    expect(harness.routeNativeElement!.textContent).toContain('Revisión manual');
  });

  it('aprueba un pago pendiente con numeroVersion y movimiento verificado', async () => {
    await abrir();
    const modal = vista.detalleModal();
    modal.abrir(51);
    http.expectOne('/api/reservas/51').flush(detallePendiente);
    http.expectOne('/api/usuarios/7').flush(clienteReserva);
    http.expectOne(r => r.url === '/api/reservas/51/comprobante' && r.params.get('numeroVersion') === '1').flush(new Blob(['img']));
    await renderizar();

    expect(modal.puedeAprobar()).toBe(true);
    modal.aprobarForm.patchValue({ cuentaReceptora: 'BCP_01', referenciaOperacion: '009821', importeVerificado: 800 });
    const acc = modal.ejecutarAprobar();
    const patch = http.expectOne('/api/reservas/51/aprobar');
    expect(patch.request.method).toBe('PATCH');
    expect(patch.request.body).toEqual({
      numeroVersion: 1,
      movimiento: { cuentaReceptora: 'BCP_01', referenciaOperacion: '009821', importeVerificado: 800 }
    });
    patch.flush({});
    await acc;

    http.expectOne(r => r.url === '/api/reservas').flush(paginaReservas);
    http.expectOne('/api/reservas/51').flush({ ...detallePendiente, estadoReserva: 'CONFIRMADA', estadoPago: 'APROBADO' });
    http.expectOne(r => r.url === '/api/reservas/51/comprobante').flush(new Blob(['img']));
  });

  it('exige confirmación explícita sin abono al resolver con CANCELAR_SIN_ABONO', async () => {
    const detalleRetenida: ReservaDetalleResponse = {
      ...detallePendiente,
      estadoReserva: 'OBSERVADA',
      estadoPago: 'RECHAZADO',
      requiereRevisionManual: true,
      numeroVersion: 2,
      detalleAdministrativo: {
        clienteId: 7, motivoRetencion: 'Segundo rechazo',
        decisiones: [{ accion: 'RETENCION', actorId: 1, motivo: 'Segundo rechazo', fecha: '2026-12-26T15:00:00' }],
        historialPago: detallePendiente.detalleAdministrativo!.historialPago
      }
    };

    await abrir();
    const modal = vista.detalleModal();
    modal.abrir(51);
    http.expectOne('/api/reservas/51').flush(detalleRetenida);
    http.expectOne('/api/usuarios/7').flush(clienteReserva);
    http.expectOne(r => r.url === '/api/reservas/51/comprobante' && r.params.get('numeroVersion') === '2').flush(new Blob(['img']));
    await renderizar();

    expect(modal.puedeAprobar()).toBe(false);
    expect(modal.puedeResolver()).toBe(true);

    modal.resolverForm.patchValue({ decision: 'CANCELAR_SIN_ABONO', motivo: 'Sin abono en cuenta', confirmarSinAbono: false });
    await modal.ejecutarResolver();
    expect(modal.errorAccion()).toContain('Debes confirmar explícitamente');
    http.expectNone('/api/reservas/51/resolver');

    modal.resolverForm.controls.confirmarSinAbono.setValue(true);
    const res = modal.ejecutarResolver();
    const patch = http.expectOne('/api/reservas/51/resolver');
    expect(patch.request.body).toEqual({
      decision: 'CANCELAR_SIN_ABONO',
      numeroVersion: 2,
      motivo: 'Sin abono en cuenta',
      movimiento: null
    });
    patch.flush({});
    await res;

    http.expectOne(r => r.url === '/api/reservas').flush(paginaReservas);
    http.expectOne('/api/reservas/51').flush({ ...detalleRetenida, estadoReserva: 'CANCELADA', resultadoCierre: 'SIN_ABONO', requiereRevisionManual: false });
    http.expectOne(r => r.url === '/api/reservas/51/comprobante').flush(new Blob(['img']));
  });

  it('muestra el detalle compartido y permite revisar versiones sin aprobar una versión antigua', async () => {
    const detalleConHistorial: ReservaDetalleResponse = {
      ...detallePendiente,
      numeroVersion: 2,
      metodoPago: 'PLIN',
      fechaEnvioComprobante: '2026-12-26T10:00:00',
      servicios: [{ id: 1, nombre: 'Transporte' }],
      itinerario: [{ numeroDia: 1, descripcion: 'Traslado al hotel' }],
      detalleAdministrativo: {
        clienteId: 7, motivoRetencion: null,
        decisiones: [],
        historialPago: {
          movimiento: null,
          versiones: [
            { numeroVersion: 1, metodoPago: 'YAPE', estado: 'RECHAZADO', fechaEnvio: '2026-12-25T09:00:00', revisadoPor: 1, fechaRevision: '2026-12-25T10:00:00', motivoRechazo: 'Ilegible' },
            { numeroVersion: 2, metodoPago: 'PLIN', estado: 'EN_REVISION', fechaEnvio: '2026-12-26T10:00:00', revisadoPor: null, fechaRevision: null, motivoRechazo: null }
          ]
        }
      }
    };
    await abrir();
    const modal = vista.detalleModal();
    modal.abrir(51);
    http.expectOne('/api/reservas/51').flush(detalleConHistorial);
    const usuario = http.expectOne('/api/usuarios/7');
    expect(usuario.request.headers.get('Authorization')).toBe('Bearer jwt-admin');
    usuario.flush(clienteReserva);
    http.expectOne(r => r.url === '/api/reservas/51/comprobante' && r.params.get('numeroVersion') === '2').flush(new Blob(['v2']));
    await renderizar();
    const dialog = modal.dialog().nativeElement;
    expect(dialog.querySelector('.services-list')?.textContent).toContain('Transporte');
    expect(dialog.querySelector('.itinerary-list')?.textContent).toContain('Traslado al hotel');
    expect(dialog.querySelector('.resubmit-box')).toBeNull();
    expect(dialog.querySelector('.customer-details')?.textContent).toContain('Luis Viajero');
    expect(dialog.querySelector('.customer-details')?.textContent).toContain('luis@example.test');
    expect(dialog.textContent).toContain('Historial de comprobantes');
    const versionAnterior = Array.from(dialog.querySelectorAll<HTMLButtonElement>('.receipt-version-controls button')).find(button => button.textContent?.trim() === 'v1')!;
    versionAnterior.click();
    http.expectOne(r => r.url === '/api/reservas/51/comprobante' && r.params.get('numeroVersion') === '1').flush(new Blob(['v1']));
    await renderizar();
    const datosPago = dialog.querySelector('.receipt-viewer')!.closest('article')!.querySelector('dl')!.textContent;
    expect(datosPago).toContain('Yape'); expect(datosPago).toContain('Rechazado'); expect(datosPago).toContain('25/12/2026 09:00');
    expect(dialog.querySelector('.receipt-preview')?.getAttribute('alt')).toContain('versión 1');
    expect(modal.detalle()?.numeroVersion).toBe(2);
    modal.aprobarForm.patchValue({ referenciaOperacion: '009821', importeVerificado: 800 });
    const aprobar = modal.ejecutarAprobar();
    const peticion = http.expectOne('/api/reservas/51/aprobar');
    expect(peticion.request.body.numeroVersion).toBe(2);
    peticion.flush({}); await aprobar;
    http.expectOne(r => r.url === '/api/reservas').flush(paginaReservas);
    http.expectOne('/api/reservas/51').flush({ ...detalleConHistorial, estadoReserva: 'CONFIRMADA', estadoPago: 'APROBADO' });
    http.expectOne(r => r.url === '/api/reservas/51/comprobante').flush(new Blob(['v2']));
  });

  it('carga la imagen con JWT y libera la imagen y el comprobante al cerrar el modal', async () => {
    const crearUrl = vi.spyOn(URL, 'createObjectURL').mockReturnValueOnce('blob:recibo').mockReturnValueOnce('blob:paquete');
    const revocarUrl = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {});
    await abrir();
    const modal = vista.detalleModal();
    modal.abrir(51);
    http.expectOne('/api/reservas/51').flush({ ...detallePendiente, paqueteImagen: '/api/paquetes/10/imagen' });
    http.expectOne('/api/usuarios/7').flush(clienteReserva);
    http.expectOne(r => r.url === '/api/reservas/51/comprobante').flush(new Blob(['recibo']));
    await renderizar();
    const imagen = http.expectOne('/api/paquetes/10/imagen');
    expect(imagen.request.headers.get('Authorization')).toBe('Bearer jwt-admin');
    imagen.flush(new Blob(['paquete'])); await renderizar();
    expect(crearUrl).toHaveBeenCalledTimes(2);
    modal.cerrar(); await renderizar();
    expect(modal.dialog().nativeElement.open).toBe(false);
    expect(revocarUrl).toHaveBeenCalledWith('blob:recibo');
    expect(revocarUrl).toHaveBeenCalledWith('blob:paquete');
  });

  it('mantiene la reserva visible si falla el cliente y reintenta solo esa consulta', async () => {
    await abrir();
    const modal = vista.detalleModal();
    modal.abrir(51);
    http.expectOne('/api/reservas/51').flush(detallePendiente);
    http.expectOne('/api/usuarios/7').flush(null, { status: 500, statusText: 'Server Error' });
    http.expectOne(r => r.url === '/api/reservas/51/comprobante').flush(new Blob(['recibo']));
    await renderizar();
    expect(modal.dialog().nativeElement.querySelector('.package-overview')?.textContent).toContain('Machu Picchu Clásico');
    expect(modal.errorCliente()).toBeTruthy();
    modal.dialog().nativeElement.querySelector<HTMLButtonElement>('.customer-card button')!.click();
    http.expectNone('/api/reservas/51');
    http.expectOne('/api/usuarios/7').flush(clienteReserva); await renderizar();
    expect(modal.errorCliente()).toBe('');
    expect(modal.dialog().nativeElement.querySelector('.customer-details')?.textContent).toContain('Luis Viajero');
  });

  it('cancela la consulta del cliente anterior al abrir otra reserva', async () => {
    await abrir();
    const modal = vista.detalleModal();
    modal.abrir(51);
    http.expectOne('/api/reservas/51').flush(detallePendiente);
    const anterior = http.expectOne('/api/usuarios/7');
    http.expectOne(r => r.url === '/api/reservas/51/comprobante').flush(new Blob(['recibo']));
    modal.abrir(52);
    expect(anterior.cancelled).toBe(true);
    expect(modal.cliente()).toBeNull();
    http.expectOne('/api/reservas/52').flush({ ...detallePendiente, id: 52, detalleAdministrativo: { ...detallePendiente.detalleAdministrativo!, clienteId: 8 } });
    http.expectOne('/api/usuarios/8').flush({ ...clienteReserva, id: 8, nombre: 'Ana', apellido: 'Viajera' });
    http.expectOne(r => r.url === '/api/reservas/52/comprobante').flush(new Blob(['recibo']));
    await renderizar();
    expect(modal.dialog().nativeElement.querySelector('.customer-details')?.textContent).toContain('Ana Viajera');
    expect(modal.dialog().nativeElement.querySelector('.customer-details')?.textContent).not.toContain('Luis Viajero');
  });
});
