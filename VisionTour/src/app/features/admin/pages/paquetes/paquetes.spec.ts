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
import { PaqueteDetalleResponse, PaquetesPaginaResponse } from '../../../paquetes/models/paquete-api';
import { PaquetesAdmin } from './paquetes';
import { fechaMinimaSalidaLima } from '../../components/paquete-crear-modal';

const pagina: PaquetesPaginaResponse = {
  content: [
    {
      id: 10,
      nombre: 'Machu Picchu Clásico',
      subtitulo: '2 días',
      destino: 'Cusco',
      precio: 799,
      duracionDias: 2,
      duracionNoches: 1,
      imagenPrincipal: '/api/paquetes/10/imagen',
      estado: 'PUBLICADO'
    }
  ],
  page: 0,
  size: 10,
  totalElements: 1,
  totalPages: 1
};

const detalle: PaqueteDetalleResponse = {
  id: 10,
  destinoId: 1,
  destino: 'Cusco',
  nombre: 'Machu Picchu Clásico',
  subtitulo: '2 días',
  descripcion: 'Experiencia completa.',
  precio: 799,
  duracionDias: 2,
  duracionNoches: 1,
  imagenPrincipal: '/api/paquetes/10/imagen',
  estado: 'PUBLICADO',
  fechaCreacion: '2026-11-28T10:00:00',
  servicios: [{ proveedorServicioId: 3, servicioId: 1, servicio: 'Transporte', proveedorId: 7, proveedor: 'Turismo Express' }],
  itinerario: [{ numeroDia: 1, descripcion: 'Llegada' }, { numeroDia: 2, descripcion: 'Visita' }],
  salidas: [{ id: 20, fechaSalida: '2026-12-20', fechaRetorno: '2026-12-21', cuposTotales: 15, cuposDisponibles: 15, estado: 'DISPONIBLE', permiteReservar: true }]
};

describe('Panel Admin — Paquetes', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;
  let vista: PaquetesAdmin;
  const confirmar = vi.fn();
  const sesionAdmin: SesionAdmin = { usuarioId: '1', nombre: 'Ana Admin', correo: 'ana@example.test', rol: 'Administrador', expiraEn: Date.now() + 900000 };

  beforeEach(() => {
    confirmar.mockReset().mockResolvedValue(true);
    if (!URL.createObjectURL) Object.defineProperty(URL, 'createObjectURL', { value: vi.fn(() => 'blob:preview'), writable: true });
    if (!URL.revokeObjectURL) Object.defineProperty(URL, 'revokeObjectURL', { value: vi.fn(), writable: true });

    TestBed.configureTestingModule({
      providers: [
        ...appConfig.providers,
        provideHttpClientTesting(),
        { provide: AuthRepository, useValue: { iniciarSesion: () => of(sesionAdmin), obtenerAccessToken: () => 'jwt-admin', obtenerSesion: () => of(null) } },
        { provide: AlertasService, useValue: { confirmar } }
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

  async function abrir(ruta = '/admin/paquetes') {
    await TestBed.inject(AuthSessionService).ingresar('ana@example.test', 'clave');
    harness = await RouterTestingHarness.create(ruta);
    vista = harness.routeDebugElement!.query(By.directive(PaquetesAdmin)).componentInstance as PaquetesAdmin;

    for (const dialog of [vista.crearModal().dialog().nativeElement, vista.detalleModal().dialog().nativeElement]) {
      Object.defineProperties(dialog, {
        showModal: { value: vi.fn(() => dialog.setAttribute('open', '')) },
        close: { value: vi.fn(() => dialog.removeAttribute('open')) }
      });
    }

    http.expectOne('/api/admin/destinos').flush([{ idDestino: 1, nombre: 'Cusco', ubicacion: 'Cusco', subtitulo: 'Andes', descripcion: 'D', imagenUrl: null, estado: true }]);
    const req = http.expectOne(r => r.url === '/api/paquetes');
    req.flush(pagina);
    await renderizar();
    return req;
  }

  it('lista paquetes con filtros y permite abrir la edición', async () => {
    await abrir('/admin/paquetes?estado=PUBLICADO&destinoId=1');
    const texto = harness.routeNativeElement!.textContent ?? '';
    expect(texto).toContain('Machu Picchu Clásico');
    expect(texto).toContain('Desactivar');
    expect(harness.routeNativeElement!.querySelector('[aria-label^="Editar "]')).not.toBeNull();
  });

  it('edita un paquete con reservas sin cambiar destino, salidas ni imagen', async () => {
    await abrir();
    harness.routeNativeElement!.querySelector<HTMLButtonElement>('[aria-label^="Editar "]')!.click();
    http.expectOne('/api/paquetes/10').flush({ ...detalle, tieneReservas: true });
    http.expectOne('/api/paquetes/proveedores-servicios').flush([]);
    await renderizar();
    const editor = vista.crearModal();
    expect(editor.form.controls.duracionDias.disabled).toBe(true);
    expect(editor.serviciosSeleccionados()).toEqual([3]);
    expect(editor.itinerarioArray.length).toBe(2);
    editor.form.patchValue({ precio: 880 });
    editor.irPaso(2);
    expect(editor.paso()).toBe(2);
    const envio = editor.guardar();
    const put = http.expectOne('/api/paquetes/10');
    expect(put.request.method).toBe('PUT');
    expect(put.request.body.has('imagen')).toBe(false);
    const lector = new FileReader();
    const json = new Promise<string>(resolve => lector.onload = () => resolve(String(lector.result)));
    lector.readAsText(put.request.body.get('datos'));
    expect(JSON.parse(await json)).toEqual({
      nombre: detalle.nombre, subtitulo: detalle.subtitulo, descripcion: detalle.descripcion,
      precio: 880, duracionDias: 2, servicios: [{ proveedorServicioId: 3 }], itinerario: detalle.itinerario
    });
    put.flush({ ...detalle, precio: 880 });
    await envio;
    http.expectOne(r => r.url === '/api/paquetes').flush(pagina);
    await renderizar();
    expect(editor.dialog().nativeElement.open).toBe(false);
  });

  it('permite agregar nuevas salidas al editar un paquete PUBLICADO sin editar las existentes y valida duplicados', async () => {
    await abrir();
    const editor = vista.crearModal();
    editor.abrir(10);
    http.expectOne('/api/paquetes/10').flush({ ...detalle, tieneReservas: false });
    http.expectOne('/api/paquetes/proveedores-servicios').flush([]);
    await renderizar();

    editor.irPaso(2);
    editor.irPaso(3);
    await renderizar();
    expect(editor.paso()).toBe(3);
    expect(editor.salidasExistentes().length).toBe(1);
    expect(editor.salidasArray.length).toBe(0);
    // Verifica que la salida existente se muestre en inputs de solo lectura (sin tabla ni botón de eliminar).
    expect(editor.dialog().nativeElement.querySelector('table')).toBeNull();
    const fechaExistente = editor.dialog().nativeElement.querySelector<HTMLInputElement>('#sal-reg-fecha-20')!;
    expect(fechaExistente.value).toBe('2026-12-20');
    expect(fechaExistente.readOnly).toBe(true);
    expect(fechaExistente.disabled).toBe(true);
    expect(fechaExistente.closest('.salida-editor-row')?.querySelector('button')).toBeNull();

    // Rechaza una fecha que ya existe en las salidas registradas del paquete.
    editor.agregarSalida();
    editor.salidasArray.at(0).patchValue({ fechaSalida: '2026-12-20', cuposTotales: 12 });
    await editor.guardar();
    expect(editor.errorSalidas()).toContain('ya está registrada');
    http.expectNone('/api/paquetes/10');

    // Con una fecha nueva válida, envía PUT y luego POST /api/paquetes/10/salidas.
    editor.salidasArray.at(0).patchValue({ fechaSalida: '2026-12-28', cuposTotales: 18 });
    const envio = editor.guardar();
    const put = http.expectOne('/api/paquetes/10');
    expect(put.request.method).toBe('PUT');
    put.flush({ ...detalle, tieneReservas: false });

    await vi.waitFor(() => {
      const postSalida = http.expectOne('/api/paquetes/10/salidas');
      expect(postSalida.request.method).toBe('POST');
      expect(postSalida.request.body).toEqual({ fechaSalida: '2026-12-28', cuposTotales: 18 });
      postSalida.flush({
        id: 21, fechaSalida: '2026-12-28', fechaRetorno: '2026-12-29',
        cuposTotales: 18, cuposDisponibles: 18, estado: 'DISPONIBLE', permiteReservar: true
      }, { status: 201, statusText: 'Created' });
    });

    await envio;
    http.expectOne(r => r.url === '/api/paquetes').flush(pagina);
    await renderizar();
    expect(editor.dialog().nativeElement.open).toBe(false);
  });

  it('en edición de paquete INACTIVO no permite agregar salidas y pregunta si descarta la edición al cancelar', async () => {
    await abrir();
    const editor = vista.crearModal();
    editor.abrir(10);
    http.expectOne('/api/paquetes/10').flush({ ...detalle, estado: 'INACTIVO', tieneReservas: false });
    http.expectOne('/api/paquetes/proveedores-servicios').flush([]);
    await renderizar();

    editor.irPaso(2);
    editor.irPaso(3);
    await renderizar();
    expect(editor.puedeAgregarSalidas()).toBe(false);
    editor.agregarSalida();
    expect(editor.salidasArray.length).toBe(0);
    expect(editor.dialog().nativeElement.textContent).toContain('Paquete inactivo');

    editor.form.patchValue({ precio: 900 });
    editor.form.markAsDirty();
    await editor.cerrar();
    expect(confirmar).toHaveBeenCalledWith(
      '¿Descartar esta edición?',
      'Los cambios no guardados del paquete se perderán.',
      'Descartar'
    );
  });

  it('completa el wizard de 3 pasos en memoria y envía un único POST /api/paquetes', async () => {
    await abrir();
    const crear = vista.crearModal();
    crear.abrir();
    http.expectOne(r => r.url === '/api/admin/destinos' && r.params.get('estado') === 'true').flush([
      { idDestino: 1, nombre: 'Cusco', ubicacion: 'Cusco', subtitulo: 'Andes', descripcion: 'D', imagenUrl: null, estado: true }
    ]);
    http.expectOne('/api/paquetes/proveedores-servicios').flush([
      { proveedorServicioId: 3, proveedorId: 7, proveedor: 'Turismo Express', servicioId: 1, servicio: 'Transporte' }
    ]);
    await renderizar();

    crear.form.patchValue({ nombre: 'Valle Sagrado', subtitulo: 'Full day', descripcion: 'Tour completo', destinoId: '1', precio: 250, duracionDias: 2 });
    crear.imagenArchivo.set(new File(['img'], 'valle.jpg', { type: 'image/jpeg' }));
    crear.irPaso(2);
    expect(crear.paso()).toBe(2);
    expect(crear.duracionNoches()).toBe(1);
    expect(crear.itinerarioArray.length).toBe(2);

    crear.alternarServicio(3, true);
    crear.itinerarioArray.at(0).get('descripcion')?.setValue('Mañana en Pisac');
    crear.itinerarioArray.at(1).get('descripcion')?.setValue('Ollantaytambo');
    crear.irPaso(3);
    expect(crear.paso()).toBe(3);

    const minFecha = fechaMinimaSalidaLima();
    crear.salidasArray.at(0).patchValue({ fechaSalida: minFecha, cuposTotales: 12 });

    const envio = crear.guardar();
    const post = http.expectOne('/api/paquetes');
    expect(post.request.method).toBe('POST');
    expect(post.request.body).toBeInstanceOf(FormData);
    post.flush(detalle, { status: 201, statusText: 'Created' });
    await envio;

    http.expectOne(r => r.url === '/api/paquetes').flush(pagina);
    await renderizar();
    expect(crear.dialog().nativeElement.open).toBe(false);
  });

  it('consulta detalle admin, desactiva paquete PUBLICADO y reactiva paquete INACTIVO con confirmación', async () => {
    await abrir();
    const det = vista.detalleModal();
    det.abrir(10);
    http.expectOne('/api/paquetes/10').flush(detalle);
    http.expectOne('/api/paquetes/10/imagen').flush(new Blob(['img'], { type: 'image/jpeg' }));
    await renderizar();

    expect(det.dialog().nativeElement.textContent).toContain('Turismo Express');

    // Desactiva paquete con confirmación.
    const des = det.cambiarEstado();
    await vi.waitFor(() => {
      const patch = http.expectOne('/api/paquetes/10/estado');
      expect(patch.request.method).toBe('PATCH');
      expect(patch.request.body).toEqual({ estado: 'INACTIVO' });
      patch.flush({ ...detalle, estado: 'INACTIVO' });
    });
    await des;
    http.expectOne(r => r.url === '/api/paquetes').flush({
      ...pagina,
      content: [{ ...pagina.content[0], estado: 'INACTIVO' }]
    });
    await renderizar();
    expect(det.dialog().nativeElement.textContent).toContain('Activar paquete');

    // Reactiva paquete INACTIVO desde el modal de detalle.
    const act = det.cambiarEstado();
    await vi.waitFor(() => {
      const patch = http.expectOne('/api/paquetes/10/estado');
      expect(patch.request.method).toBe('PATCH');
      expect(patch.request.body).toEqual({ estado: 'PUBLICADO' });
      patch.flush({ ...detalle, estado: 'PUBLICADO' });
    });
    await act;
    http.expectOne(r => r.url === '/api/paquetes').flush(pagina);
    expect(confirmar).toHaveBeenCalledTimes(2);
  });

  it('muestra botón Activar en la tabla para un paquete INACTIVO y envía PATCH PUBLICADO', async () => {
    await abrir();
    const botonActivar = () => harness.routeNativeElement!.querySelector<HTMLButtonElement>('[aria-label="Activar paquete Machu Picchu Clásico"]');
    vista.recargar();
    http.expectOne(r => r.url === '/api/paquetes').flush({
      ...pagina,
      content: [{ ...pagina.content[0], estado: 'INACTIVO' }]
    });
    await renderizar();

    expect(botonActivar()).not.toBeNull();
    botonActivar()!.click();
    await vi.waitFor(() => {
      const patch = http.expectOne('/api/paquetes/10/estado');
      expect(patch.request.method).toBe('PATCH');
      expect(patch.request.body).toEqual({ estado: 'PUBLICADO' });
      patch.flush({ ...detalle, estado: 'PUBLICADO' });
    });
    http.expectOne(r => r.url === '/api/paquetes').flush(pagina);
    await renderizar();
    expect(vista.mensaje()).toContain('activado correctamente');
  });

  it('organiza el detalle en cuatro secciones, muestra la disponibilidad sin formulario de alta y abre en Info general', async () => {
    await abrir();
    const det = vista.detalleModal();
    det.abrir(10);
    http.expectOne('/api/paquetes/10').flush(detalle);
    http.expectOne('/api/paquetes/10/imagen').flush(new Blob(['img'], { type: 'image/jpeg' }));
    await renderizar();
    const modal = det.dialog().nativeElement;
    const tab = (id: string) => modal.querySelector<HTMLButtonElement>(`#paquete-detalle-tab-${id}`)!;
    const panel = (id: string) => modal.querySelector<HTMLElement>(`#paquete-detalle-panel-${id}`)!;
    expect(Array.from(modal.querySelectorAll('[role="tab"]')).map(t => t.textContent?.trim())).toEqual(['Info general', 'Itinerario', 'Servicios', 'Disponibilidad']);
    expect(panel('general').hidden).toBe(false); expect(panel('disponibilidad').hidden).toBe(true);
    tab('itinerario').click(); await renderizar();
    expect(panel('itinerario').hidden).toBe(false); expect(panel('itinerario').textContent).toContain('Llegada');
    tab('servicios').click(); await renderizar();
    expect(panel('servicios').hidden).toBe(false); expect(panel('servicios').textContent).toContain('Turismo Express');
    tab('servicios').dispatchEvent(new KeyboardEvent('keydown', { key: 'End', bubbles: true, cancelable: true }));
    await renderizar();
    expect(panel('disponibilidad').hidden).toBe(false); expect(document.activeElement).toBe(tab('disponibilidad'));
    expect(panel('disponibilidad').querySelector('form')).toBeNull();
    expect(panel('disponibilidad').textContent).toContain('Disponibilidad registrada');
    expect(panel('disponibilidad').textContent).toContain('2026-12-20');
    tab('general').click(); await renderizar(); tab('disponibilidad').click(); await renderizar();
    http.expectNone('/api/paquetes/10'); http.expectNone('/api/paquetes/10/imagen');
    det.cerrar(); det.abrir(10);
    http.expectOne('/api/paquetes/10').flush(detalle);
    http.expectOne('/api/paquetes/10/imagen').flush(new Blob(['img'], { type: 'image/jpeg' })); await renderizar();
    expect(det.seccion()).toBe('general'); expect(panel('general').hidden).toBe(false);
  });
});
