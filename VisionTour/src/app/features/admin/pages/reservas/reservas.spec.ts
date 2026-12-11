import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { RouterTestingHarness } from '@angular/router/testing';
import { of } from 'rxjs';
import { appConfig } from '../../../../app.config';
import { AuthSessionService } from '../../../../core/auth/auth-session.service';
import { AlertasService } from '../../../../core/services/alertas.service';
import { AuthRepository } from '../../../auth/data-access/auth.repository';
import { SesionAdmin } from '../../../auth/models/sesion';
import { ReservaDetalleResponse, ReservasPaginaResponse } from '../../../reservas/models/reserva';
import { DetalleReservaAdmin } from './detalle-reserva-admin';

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

  async function abrirListado(ruta = '/admin/reservas', datos = paginaReservas) {
    await TestBed.inject(AuthSessionService).ingresar('ana@example.test', 'clave');
    harness = await RouterTestingHarness.create(ruta);
    const req = http.expectOne(r => r.url === '/api/reservas');
    req.flush(datos);
    await renderizar();
    return req;
  }

  async function abrirDetalle(id = 51): Promise<DetalleReservaAdmin> {
    await TestBed.inject(AuthSessionService).ingresar('ana@example.test', 'clave');
    harness = await RouterTestingHarness.create(`/admin/reservas/${id}`);
    return harness.routeDebugElement!.query(By.directive(DetalleReservaAdmin)).componentInstance as DetalleReservaAdmin;
  }

  it('filtra por EstadoReserva, muestra revisión manual y enlaza a la página de detalle', async () => {
    await abrirListado('/admin/reservas?estado=OBSERVADA', {
      ...paginaReservas,
      content: [{ ...paginaReservas.content[0], estadoReserva: 'OBSERVADA', estadoPago: 'RECHAZADO', requiereRevisionManual: true }]
    });
    expect(harness.routeNativeElement!.textContent).toContain('Revisión manual');
    const enlace = harness.routeNativeElement!.querySelector<HTMLAnchorElement>('a.detail-action');
    expect(enlace?.getAttribute('href')).toBe('/admin/reservas/51');
  });

  it('aprueba un pago pendiente con numeroVersion y movimiento verificado', async () => {
    const pagina = await abrirDetalle(51);
    http.expectOne('/api/reservas/51').flush(detallePendiente);
    http.expectOne('/api/usuarios/7').flush(clienteReserva);
    http.expectOne(r => r.url === '/api/reservas/51/comprobante' && r.params.get('numeroVersion') === '1').flush(new Blob(['img']));
    await renderizar();

    expect(pagina.puedeAprobar()).toBe(true);
    pagina.aprobarForm.patchValue({ cuentaReceptora: 'BCP_01', referenciaOperacion: '009821', importeVerificado: 800 });
    const acc = pagina.ejecutarAprobar();
    const patch = http.expectOne('/api/reservas/51/aprobar');
    expect(patch.request.method).toBe('PATCH');
    expect(patch.request.body).toEqual({
      numeroVersion: 1,
      movimiento: { cuentaReceptora: 'BCP_01', referenciaOperacion: '009821', importeVerificado: 800 }
    });
    patch.flush({});
    await acc;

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

    const pagina = await abrirDetalle(51);
    http.expectOne('/api/reservas/51').flush(detalleRetenida);
    http.expectOne('/api/usuarios/7').flush(clienteReserva);
    http.expectOne(r => r.url === '/api/reservas/51/comprobante' && r.params.get('numeroVersion') === '2').flush(new Blob(['img']));
    await renderizar();

    expect(pagina.puedeAprobar()).toBe(false);
    expect(pagina.puedeResolver()).toBe(true);

    pagina.resolverForm.patchValue({ decision: 'CANCELAR_SIN_ABONO', motivo: 'Sin abono en cuenta', confirmarSinAbono: false });
    await pagina.ejecutarResolver();
    expect(pagina.errorAccion()).toContain('confirmación');
    http.expectNone('/api/reservas/51/resolver');

    pagina.resolverForm.controls.confirmarSinAbono.setValue(true);
    const res = pagina.ejecutarResolver();
    const patch = http.expectOne('/api/reservas/51/resolver');
    expect(patch.request.body).toEqual({
      decision: 'CANCELAR_SIN_ABONO',
      numeroVersion: 2,
      motivo: 'Sin abono en cuenta',
      movimiento: null
    });
    patch.flush({});
    await res;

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
    const pagina = await abrirDetalle(51);
    http.expectOne('/api/reservas/51').flush(detalleConHistorial);
    const usuario = http.expectOne('/api/usuarios/7');
    expect(usuario.request.headers.get('Authorization')).toBe('Bearer jwt-admin');
    usuario.flush(clienteReserva);
    http.expectOne(r => r.url === '/api/reservas/51/comprobante' && r.params.get('numeroVersion') === '2').flush(new Blob(['v2']));
    await renderizar();
    const vistaDom = harness.routeNativeElement!;
    expect(vistaDom.querySelector('.services-list')?.textContent).toContain('Transporte');
    expect(vistaDom.querySelector('.itinerary-list')?.textContent).toContain('Traslado al hotel');
    expect(vistaDom.querySelector('.resubmit-box')).toBeNull();
    expect(vistaDom.querySelector('.customer-details')?.textContent).toContain('Luis Viajero');
    expect(vistaDom.querySelector('.customer-details')?.textContent).toContain('luis@example.test');
    expect(vistaDom.querySelector('#obs-motivo')).toBeNull();
    expect(vistaDom.textContent).toContain('Historial de comprobantes');
    const versionAnterior = Array.from(vistaDom.querySelectorAll<HTMLButtonElement>('.receipt-version-controls button')).find(button => button.textContent?.trim() === 'v1')!;
    versionAnterior.click();
    http.expectOne(r => r.url === '/api/reservas/51/comprobante' && r.params.get('numeroVersion') === '1').flush(new Blob(['v1']));
    await renderizar();
    const datosPago = vistaDom.querySelector('.receipt-viewer')!.closest('article')!.querySelector('dl')!.textContent;
    expect(datosPago).toContain('Yape'); expect(datosPago).toContain('Rechazado'); expect(datosPago).toContain('25/12/2026 09:00');
    expect(vistaDom.querySelector('.receipt-preview')?.getAttribute('alt')).toContain('versión 1');
    expect(pagina.detalle()?.numeroVersion).toBe(2);
    pagina.aprobarForm.patchValue({ referenciaOperacion: '009821', importeVerificado: 800 });
    const aprobar = pagina.ejecutarAprobar();
    const peticion = http.expectOne('/api/reservas/51/aprobar');
    expect(peticion.request.body.numeroVersion).toBe(2);
    peticion.flush({}); await aprobar;
    http.expectOne('/api/reservas/51').flush({ ...detalleConHistorial, estadoReserva: 'CONFIRMADA', estadoPago: 'APROBADO' });
    http.expectOne(r => r.url === '/api/reservas/51/comprobante').flush(new Blob(['v2']));
  });

  it('carga la imagen con JWT y libera la imagen y el comprobante al salir de la página', async () => {
    const crearUrl = vi.spyOn(URL, 'createObjectURL').mockReturnValueOnce('blob:recibo').mockReturnValueOnce('blob:paquete');
    const revocarUrl = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {});
    await abrirDetalle(51);
    http.expectOne('/api/reservas/51').flush({ ...detallePendiente, paqueteImagen: '/api/paquetes/10/imagen' });
    http.expectOne('/api/usuarios/7').flush(clienteReserva);
    http.expectOne(r => r.url === '/api/reservas/51/comprobante').flush(new Blob(['recibo']));
    await renderizar();
    const imagen = http.expectOne('/api/paquetes/10/imagen');
    expect(imagen.request.headers.get('Authorization')).toBe('Bearer jwt-admin');
    imagen.flush(new Blob(['paquete'])); await renderizar();
    expect(crearUrl).toHaveBeenCalledTimes(2);
    await harness.navigateByUrl('/admin/reservas');
    http.expectOne(r => r.url === '/api/reservas').flush(paginaReservas);
    await renderizar();
    expect(revocarUrl).toHaveBeenCalledWith('blob:recibo');
    expect(revocarUrl).toHaveBeenCalledWith('blob:paquete');
  });

  it('mantiene la reserva visible si falla el cliente y reintenta solo esa consulta', async () => {
    const pagina = await abrirDetalle(51);
    http.expectOne('/api/reservas/51').flush(detallePendiente);
    http.expectOne('/api/usuarios/7').flush(null, { status: 500, statusText: 'Server Error' });
    http.expectOne(r => r.url === '/api/reservas/51/comprobante').flush(new Blob(['recibo']));
    await renderizar();
    const vistaDom = harness.routeNativeElement!;
    expect(vistaDom.querySelector('.package-overview')?.textContent).toContain('Machu Picchu Clásico');
    expect(pagina.errorCliente()).toBeTruthy();
    vistaDom.querySelector<HTMLButtonElement>('.customer-card button')!.click();
    http.expectNone('/api/reservas/51');
    http.expectOne('/api/usuarios/7').flush(clienteReserva); await renderizar();
    expect(pagina.errorCliente()).toBe('');
    expect(vistaDom.querySelector('.customer-details')?.textContent).toContain('Luis Viajero');
  });

  it('cancela la consulta del cliente anterior al navegar a otra reserva', async () => {
    const pagina = await abrirDetalle(51);
    http.expectOne('/api/reservas/51').flush(detallePendiente);
    const anterior = http.expectOne('/api/usuarios/7');
    http.expectOne(r => r.url === '/api/reservas/51/comprobante').flush(new Blob(['recibo']));
    await harness.navigateByUrl('/admin/reservas/52');
    expect(anterior.cancelled).toBe(true);
    expect(pagina.cliente()).toBeNull();
    http.expectOne('/api/reservas/52').flush({ ...detallePendiente, id: 52, detalleAdministrativo: { ...detallePendiente.detalleAdministrativo!, clienteId: 8 } });
    http.expectOne('/api/usuarios/8').flush({ ...clienteReserva, id: 8, nombre: 'Ana', apellido: 'Viajera' });
    http.expectOne(r => r.url === '/api/reservas/52/comprobante').flush(new Blob(['recibo']));
    await renderizar();
    const vistaDom = harness.routeNativeElement!;
    expect(vistaDom.querySelector('.customer-details')?.textContent).toContain('Ana Viajera');
    expect(vistaDom.querySelector('.customer-details')?.textContent).not.toContain('Luis Viajero');
  });

  it('cancela una reserva confirmada futura enviando PATCH /cancelar y muestra aviso de devolución manual', async () => {
    vi.spyOn(TestBed.inject(AlertasService), 'confirmar').mockResolvedValue(true);
    const pagina = await abrirDetalle(51);
    const detalleConfirmada: ReservaDetalleResponse = {
      ...detallePendiente,
      estadoReserva: 'CONFIRMADA',
      estadoPago: 'APROBADO',
      fechaSalida: '2027-06-20'
    };
    http.expectOne('/api/reservas/51').flush(detalleConfirmada);
    http.expectOne('/api/usuarios/7').flush(clienteReserva);
    http.expectOne(r => r.url === '/api/reservas/51/comprobante').flush(new Blob(['recibo']));
    await renderizar();

    expect(pagina.puedeCancelarConfirmada()).toBe(true);
    pagina.seleccionarAccion('cancelar');
    pagina.cancelarForm.patchValue({ motivo: 'Cliente desistió por WhatsApp' });

    const ejecucion = pagina.ejecutarCancelar();
    await Promise.resolve();
    const req = http.expectOne('/api/reservas/51/cancelar');
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual({ motivo: 'Cliente desistió por WhatsApp', montoDevolucion: null });
    req.flush({
      reservaId: 51,
      estadoReserva: 'CANCELADA',
      estadoPago: 'APROBADO',
      resultadoCierre: 'CON_DEVOLUCION',
      requiereDevolucion: true,
      porcentajeAplicado: 100,
      montoDevuelto: 800
    });
    await ejecucion;

    expect(pagina.mensajeAccion()).toContain('800.00');
    expect(pagina.mensajeAccion()).toContain('Devolución pendiente');
    http.expectOne('/api/reservas/51').flush({ ...detalleConfirmada, estadoReserva: 'CANCELADA', resultadoCierre: 'CON_DEVOLUCION' });
    http.expectOne(r => r.url === '/api/reservas/51/comprobante').flush(new Blob(['recibo']));
  });

  it('permite elegir en reserva retenida entre cancelar con devolución (montoDevolucion) y sin devolución', async () => {
    vi.spyOn(TestBed.inject(AlertasService), 'confirmar').mockResolvedValue(true);
    const pagina = await abrirDetalle(51);
    const detalleRetenida: ReservaDetalleResponse = {
      ...detallePendiente,
      estadoReserva: 'OBSERVADA',
      estadoPago: 'RECHAZADO',
      requiereRevisionManual: true
    };
    http.expectOne('/api/reservas/51').flush(detalleRetenida);
    http.expectOne('/api/usuarios/7').flush(clienteReserva);
    http.expectOne(r => r.url === '/api/reservas/51/comprobante').flush(new Blob(['recibo']));
    await renderizar();

    // Opción 1: cancelar con devolución (abono parcial S/ 400)
    pagina.seleccionarAccion('cancelar');
    pagina.cancelarForm.patchValue({
      tipoCancelacion: 'CON_DEVOLUCION',
      motivo: 'Abono parcial sin servicio',
      montoDevolucion: 400
    });
    const ejecucionCon = pagina.ejecutarCancelar();
    await Promise.resolve();
    const reqCon = http.expectOne('/api/reservas/51/cancelar');
    expect(reqCon.request.method).toBe('PATCH');
    expect(reqCon.request.body).toEqual({ motivo: 'Abono parcial sin servicio', montoDevolucion: 400 });
    reqCon.flush({
      reservaId: 51,
      estadoReserva: 'CANCELADA',
      estadoPago: 'RECHAZADO',
      resultadoCierre: 'CON_DEVOLUCION',
      requiereDevolucion: true,
      porcentajeAplicado: 100,
      montoDevuelto: 400
    });
    await ejecucionCon;
    http.expectOne('/api/reservas/51').flush(detalleRetenida);
    http.expectOne(r => r.url === '/api/reservas/51/comprobante').flush(new Blob(['recibo']));
    await renderizar();

    // Opción 2: cancelar sin devolución (delega a /resolver con CANCELAR_SIN_ABONO)
    pagina.seleccionarAccion('cancelar');
    pagina.cancelarForm.patchValue({
      tipoCancelacion: 'SIN_DEVOLUCION',
      motivo: 'Sin abono en cuentas',
      confirmarSinAbono: true
    });
    const ejecucionSin = pagina.ejecutarCancelar();
    await Promise.resolve();
    const reqSin = http.expectOne('/api/reservas/51/resolver');
    expect(reqSin.request.method).toBe('PATCH');
    expect(reqSin.request.body.decision).toBe('CANCELAR_SIN_ABONO');
    reqSin.flush({});
    await ejecucionSin;
    http.expectOne('/api/reservas/51').flush({ ...detalleRetenida, estadoReserva: 'CANCELADA', resultadoCierre: 'SIN_ABONO' });
    http.expectOne(r => r.url === '/api/reservas/51/comprobante').flush(new Blob(['recibo']));
  });

  it('filtra reservas por estadoDevolucion=PENDIENTE en el listado admin', async () => {
    // Inicia sesión de admin y carga el listado sin filtro de devolución.
    const inicial = await abrirListado('/admin/reservas', { content: [], page: 0, size: 10, totalElements: 0, totalPages: 0 });
    expect(inicial.request.params.has('estadoDevolucion')).toBe(false);

    const botones = Array.from(harness.routeNativeElement!.querySelectorAll<HTMLButtonElement>('.status-tabs button'));
    const tabPendienteDev = botones.find(b => b.textContent?.includes('Pendiente de devolución'));
    expect(tabPendienteDev).toBeTruthy();
    tabPendienteDev!.click();
    await renderizar();

    const req = http.expectOne(r => r.url === '/api/reservas' && r.params.get('estadoDevolucion') === 'PENDIENTE');
    req.flush({
      content: [{
        id: 51, paqueteNombre: 'Machu Picchu Clásico', paqueteImagen: '/api/paquetes/1/imagen',
        destinoNombre: 'Cusco', destinoUbicacion: 'Cusco, Perú', fechaSalida: '2026-12-28',
        cantidadPersonas: 2, precioTotal: 800, estadoReserva: 'CANCELADA', estadoPago: 'APROBADO',
        fechaReserva: '2026-12-25T09:00:00', requiereRevisionManual: false, estadoDevolucion: 'PENDIENTE'
      }],
      page: 0, size: 10, totalElements: 1, totalPages: 1
    });
    await renderizar();

    expect(harness.routeNativeElement!.textContent).toContain('Devolución pendiente');
  });

  it('permite completar una devolución pendiente desde el modal y cargar luego su comprobante', async () => {
    const pagina = await abrirDetalle(51);
    const detallePendienteDevolucion: ReservaDetalleResponse = {
      ...detallePendiente,
      estadoReserva: 'CANCELADA',
      estadoPago: 'APROBADO',
      resultadoCierre: 'CON_DEVOLUCION',
      detalleAdministrativo: {
        ...detallePendiente.detalleAdministrativo!,
        devolucionAdmin: {
          id: 9,
          reservaId: 51,
          pagoId: 100,
          estado: 'PENDIENTE',
          montoDevuelto: 560,
          fechaSolicitud: '2026-12-26T10:00:00',
          metodoDevolucion: null,
          cuentaOrigen: null,
          referenciaOperacion: null,
          destinoDevolucion: null,
          procesadoPor: null,
          fechaDevolucion: null,
          tieneComprobante: false
        }
      }
    };

    http.expectOne('/api/reservas/51').flush(detallePendienteDevolucion);
    http.expectOne('/api/usuarios/7').flush(clienteReserva);
    http.expectOne(r => r.url === '/api/reservas/51/comprobante').flush(new Blob(['recibo']));
    await renderizar();

    const dialog = harness.routeNativeElement!.querySelector<HTMLDialogElement>('dialog.record-dialog')!;
    // Verificamos que el <dialog> se oculte antes de abrir SweetAlert2 (evita bloqueo por Top Layer).
    vi.spyOn(TestBed.inject(AlertasService), 'confirmar').mockImplementation(async () => {
      expect(dialog.hasAttribute('open')).toBe(false);
      return true;
    });

    expect(pagina.puedeRegistrarDevolucion()).toBe(true);
    pagina.abrirModalDevolucion();
    expect(dialog.hasAttribute('open')).toBe(true);
    pagina.devolucionForm.patchValue({
      metodoDevolucion: 'YAPE',
      cuentaOrigen: 'BCP_01',
      referenciaOperacion: 'OP-DEV-900',
      destinoDevolucion: 'Yape 999***222',
      observacion: 'Reembolso 70%'
    });
    pagina.archivoDevolucion.set(new File(['img'], 'constancia.png', { type: 'image/png' }));

    const ejecucion = pagina.ejecutarRegistrarDevolucion();
    await Promise.resolve();
    const req = http.expectOne('/api/reservas/51/devolucion/completar');
    expect(req.request.method).toBe('PATCH');
    req.flush({
      id: 9, reservaId: 51, pagoId: 100, estado: 'COMPLETADA', montoDevuelto: 560,
      fechaSolicitud: '2026-12-26T10:00:00', metodoDevolucion: 'YAPE', cuentaOrigen: 'BCP_01',
      referenciaOperacion: 'OP-DEV-900', destinoDevolucion: 'Yape 999***222', procesadoPor: 3,
      fechaDevolucion: '2026-12-26T12:00:00', tieneComprobante: true
    });
    await ejecucion;

    expect(pagina.mensajeAccion()).toContain('560.00');
    http.expectOne('/api/reservas/51').flush({
      ...detallePendienteDevolucion,
      detalleAdministrativo: {
        ...detallePendienteDevolucion.detalleAdministrativo!,
        devolucionAdmin: {
          id: 9, reservaId: 51, pagoId: 100, estado: 'COMPLETADA', montoDevuelto: 560,
          fechaSolicitud: '2026-12-26T10:00:00', metodoDevolucion: 'YAPE', cuentaOrigen: 'BCP_01',
          referenciaOperacion: 'OP-DEV-900', destinoDevolucion: 'Yape 999***222', procesadoPor: 3,
          fechaDevolucion: '2026-12-26T12:00:00', tieneComprobante: true
        }
      }
    });
    http.expectOne(r => r.url === '/api/reservas/51/comprobante').flush(new Blob(['recibo']));
    // El comprobante de devolución se descarga al abrir el modal "Ver devolución".
    http.expectNone('/api/reservas/51/devolucion/comprobante');
    await renderizar();

    expect(harness.routeNativeElement!.textContent).toContain('Devolución: Completada');
    const botonVer = harness.routeNativeElement!.querySelector<HTMLButtonElement>('.admin-refund-trigger button');
    expect(botonVer?.textContent).toContain('Ver devolución');
    botonVer!.click();
    await renderizar();

    const reqImgDev = http.expectOne('/api/reservas/51/devolucion/comprobante');
    expect(reqImgDev.request.responseType).toBe('blob');
    reqImgDev.flush(new Blob(['constancia'], { type: 'image/png' }));
    await renderizar();

    expect(harness.routeNativeElement!.textContent).toContain('OP-DEV-900');
  });
});
