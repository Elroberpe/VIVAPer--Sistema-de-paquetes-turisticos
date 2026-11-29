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
    motivoRetencion: null,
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
        motivoRetencion: 'Segundo rechazo',
        decisiones: [{ accion: 'RETENCION', actorId: 1, motivo: 'Segundo rechazo', fecha: '2026-12-26T15:00:00' }],
        historialPago: detallePendiente.detalleAdministrativo!.historialPago
      }
    };

    await abrir();
    const modal = vista.detalleModal();
    modal.abrir(51);
    http.expectOne('/api/reservas/51').flush(detalleRetenida);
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
});
