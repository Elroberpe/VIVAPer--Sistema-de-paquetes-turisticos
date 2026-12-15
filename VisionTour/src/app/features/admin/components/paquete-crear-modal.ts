import { Component, DestroyRef, ElementRef, computed, inject, output, signal, viewChild } from '@angular/core';
import { FormArray, FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subscription, firstValueFrom, forkJoin, of } from 'rxjs';
import { AlertasService } from '../../../core/services/alertas.service';
import { AuthSessionService } from '../../../core/auth/auth-session.service';
import { extraerErroresCampos, mensajeErrorApi } from '../../../core/http/api-error';
import { validarArchivoImagen } from '../../../shared/validators/imagen-archivo';
import { DestinosRepository } from '../../destinos/data-access/destinos.repository';
import { Destino } from '../../destinos/models/destino';
import { PaquetesRepository } from '../../paquetes/data-access/paquetes.repository';
import {
  CrearPaqueteRequest,
  EstadoPaquete,
  PaqueteDetalleResponse,
  ProveedorServicioDisponibleResponse,
  SalidaProgramadaResponse
} from '../../paquetes/models/paquete-api';

/** Devuelve la fecha mínima (hoy + 2 días) en formato YYYY-MM-DD para zona horaria America/Lima. */
export function fechaMinimaSalidaLima(referencia = new Date()): string {
  const limaStr = new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Lima' }).format(referencia);
  const [anio, mes, dia] = limaStr.split('-').map(Number);
  const utc = new Date(Date.UTC(anio, mes - 1, dia));
  utc.setUTCDate(utc.getUTCDate() + 2);
  return utc.toISOString().slice(0, 10);
}

@Component({
  selector: 'vp-paquete-crear-modal',
  imports: [ReactiveFormsModule],
  templateUrl: './paquete-crear-modal.html',
  styleUrls: ['../pages/gestion.css', '../pages/paquetes/paquetes.css']
})
export class PaqueteCrearModal {
  private readonly repo = inject(PaquetesRepository);
  private readonly destinosRepo = inject(DestinosRepository);
  private readonly alertas = inject(AlertasService);
  private readonly auth = inject(AuthSessionService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder).nonNullable;

  private consulta?: Subscription;
  private cerrando = false;

  readonly creado = output<PaqueteDetalleResponse>();
  readonly actualizado = output<PaqueteDetalleResponse>();
  readonly paqueteId = signal<number | null>(null);
  readonly editando = computed(() => this.paqueteId() !== null);
  readonly destinoActual = signal('');
  readonly estadoActual = signal<EstadoPaquete | null>(null);
  // Salidas ya registradas en el paquete (solo lectura en edición; nunca se editan ni eliminan).
  readonly salidasExistentes = signal<SalidaProgramadaResponse[]>([]);
  readonly puedeAgregarSalidas = computed(() => !this.editando() || this.estadoActual() === 'PUBLICADO');
  readonly serviciosInactivos = signal<number[]>([]);
  readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('modal');

  readonly paso = signal<1 | 2 | 3>(1);
  readonly cargandoCatalogos = signal(false);
  readonly catalogosListos = signal(false);
  readonly errorCatalogos = signal('');
  readonly guardando = signal(false);
  readonly error = signal('');
  readonly erroresCampos = signal<Record<string, string>>({});

  readonly destinos = signal<Destino[]>([]);
  readonly proveedoresServicios = signal<ProveedorServicioDisponibleResponse[]>([]);
  readonly serviciosSeleccionados = signal<number[]>([]);
  readonly errorServicios = signal('');
  readonly errorSalidas = signal('');

  readonly imagenArchivo = signal<File | null>(null);
  readonly imagenPreview = signal<string | null>(null);
  readonly errorImagen = signal('');
  readonly fechaMinima = signal(fechaMinimaSalidaLima());

  readonly form = this.fb.group({
    nombre: ['', [Validators.required, Validators.pattern(/\S/), Validators.maxLength(150)]],
    subtitulo: ['', [Validators.maxLength(150)]],
    descripcion: ['', [Validators.required, Validators.pattern(/\S/)]],
    destinoId: ['', Validators.required],
    precio: [100, [Validators.required, Validators.min(0.01), Validators.max(99999999.99), Validators.pattern(/^\d+(\.\d{1,2})?$/)]],
    duracionDias: [1, [Validators.required, Validators.min(1), Validators.pattern(/^\d+$/)]],
    itinerario: this.fb.array<FormGroup>([]),
    salidas: this.fb.array<FormGroup>([])
  });

  readonly diasActuales = signal(1);
  readonly duracionNoches = computed(() => Math.max(0, this.diasActuales() - 1));
  readonly listaErroresCampos = computed(() => Object.entries(this.erroresCampos()));

  constructor() {
    this.destroyRef.onDestroy(() => this.limpiarPreview());
    this.sincronizarItinerario(1);
    this.agregarSalida();

    this.form.controls.duracionDias.valueChanges.pipe(takeUntilDestroyed()).subscribe(valor => {
      const dias = Number(valor);
      if (Number.isInteger(dias) && dias >= 1 && dias <= 60) {
        this.diasActuales.set(dias);
        this.sincronizarItinerario(dias);
      }
    });
  }

  get itinerarioArray() { return this.form.controls.itinerario; }
  get salidasArray() { return this.form.controls.salidas; }

  abrir(id: number | null = null) {
    if (this.guardando() || this.cerrando || this.dialog().nativeElement.open || !this.auth.esAdministrador()) return;
    this.reiniciarFormulario();
    this.paqueteId.set(id);
    this.fechaMinima.set(fechaMinimaSalidaLima());
    this.dialog().nativeElement.showModal();
    this.cargarCatalogos();
  }

  cargarCatalogos() {
    this.consulta?.unsubscribe();
    this.cargandoCatalogos.set(true);
    this.errorCatalogos.set('');
    this.catalogosListos.set(false);
    const id = this.paqueteId();
    this.consulta = forkJoin({
      detalle: id ? this.repo.detalleAdmin(id) : of(null),
      destinos: id ? of([] as Destino[]) : this.destinosRepo.listar({ estado: true }),
      proveedoresServicios: this.repo.listarProveedoresServicios()
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: ({ destinos, proveedoresServicios, detalle }) => {
        this.destinos.set(destinos);
        this.proveedoresServicios.set(proveedoresServicios);
        if (detalle) this.cargarPaquete(detalle, proveedoresServicios);
        this.catalogosListos.set(true);
        this.cargandoCatalogos.set(false);
      },
      error: error => {
        this.errorCatalogos.set(mensajeErrorApi(error, 'No pudimos cargar los destinos ni servicios disponibles.'));
        this.cargandoCatalogos.set(false);
      }
    });
  }

  private cargarPaquete(detalle: PaqueteDetalleResponse, activos: ProveedorServicioDisponibleResponse[]) {
    const { nombre, subtitulo, descripcion, destinoId, precio, duracionDias } = detalle;
    this.destinoActual.set(detalle.destino);
    this.estadoActual.set(detalle.estado);
    this.salidasExistentes.set(detalle.salidas ?? []);
    // En edición las salidas nuevas son opcionales, por eso iniciamos el arreglo vacío.
    this.salidasArray.clear({ emitEvent: false });
    this.form.patchValue({ nombre, subtitulo: subtitulo ?? '', descripcion, destinoId: String(destinoId), precio, duracionDias });
    if (detalle.tieneReservas !== false) this.form.controls.duracionDias.disable({ emitEvent: false });
    if (this.itinerarioArray.length !== duracionDias) this.sincronizarItinerario(duracionDias);
    for (const dia of detalle.itinerario) {
      this.itinerarioArray.at(dia.numeroDia - 1)?.patchValue({ descripcion: dia.descripcion });
    }
    const ids = new Set(activos.map(ps => ps.proveedorServicioId));
    const anteriores = detalle.servicios.filter(ps => !ids.has(ps.proveedorServicioId));
    this.serviciosInactivos.set(anteriores.map(ps => ps.proveedorServicioId));
    this.proveedoresServicios.set([...activos, ...anteriores]);
    this.serviciosSeleccionados.set(detalle.servicios.map(ps => ps.proveedorServicioId));
    this.form.markAsPristine();
  }

  seleccionarImagen(event: Event) {
    const input = event.target as HTMLInputElement;
    const archivo = input.files?.[0] ?? null;
    this.limpiarPreview();
    this.imagenArchivo.set(archivo);
    const err = this.editando() && !archivo ? null : validarArchivoImagen(archivo, 'la imagen principal');
    this.errorImagen.set(err ?? '');
    if (!err && archivo) {
      this.imagenPreview.set(URL.createObjectURL(archivo));
    }
    this.form.markAsDirty();
  }

  alternarServicio(proveedorServicioId: number, checked: boolean) {
    if (this.guardando()) return;
    this.serviciosSeleccionados.update(lista =>
      checked ? [...new Set([...lista, proveedorServicioId])] : lista.filter(id => id !== proveedorServicioId)
    );
    this.errorServicios.set('');
    this.form.markAsDirty();
  }

  agregarSalida() {
    if (this.guardando() || (this.editando() && !this.puedeAgregarSalidas())) return;
    const min = this.fechaMinima();
    this.salidasArray.push(this.fb.group({
      fechaSalida: [min, Validators.required],
      cuposTotales: [10, [Validators.required, Validators.min(1), Validators.pattern(/^\d+$/)]]
    }));
    this.errorSalidas.set('');
    this.form.markAsDirty();
  }

  quitarSalida(indice: number) {
    // Al crear es obligatoria al menos 1 salida; al editar las nuevas salidas son opcionales.
    if (!this.editando() && this.salidasArray.length <= 1) return;
    this.salidasArray.removeAt(indice);
    this.errorSalidas.set('');
    this.form.markAsDirty();
  }

  irPaso(destino: 1 | 2 | 3) {
    if (this.guardando() || !this.catalogosListos()) return;
    this.error.set('');
    if (destino > this.paso()) {
      if (this.paso() === 1 && !this.validarPaso1()) return;
      if (this.paso() === 2 && !this.validarPaso2()) return;
    }
    this.paso.set(destino);
  }

  async guardar() {
    if (this.guardando() || !this.catalogosListos()) return;
    this.error.set('');
    this.erroresCampos.set({});

    if (!this.validarPaso1()) { this.paso.set(1); return; }
    if (!this.validarPaso2()) { this.paso.set(2); return; }
    if (!this.validarPaso3()) { this.paso.set(3); return; }

    const valores = this.form.getRawValue();
    const solicitud: CrearPaqueteRequest = {
      nombre: valores.nombre.trim(),
      subtitulo: valores.subtitulo.trim() || null,
      descripcion: valores.descripcion.trim(),
      destinoId: Number(valores.destinoId),
      precio: Number(Number(valores.precio).toFixed(2)),
      duracionDias: Number(valores.duracionDias),
      servicios: this.serviciosSeleccionados().map(proveedorServicioId => ({ proveedorServicioId })),
      itinerario: this.itinerarioArray.getRawValue().map((item, idx) => ({
        numeroDia: idx + 1,
        descripcion: String(item['descripcion']).trim()
      })),
      salidas: this.salidasArray.getRawValue().map(item => ({
        fechaSalida: String(item['fechaSalida']),
        cuposTotales: Number(item['cuposTotales'])
      }))
    };

    this.guardando.set(true);
    let paqueteActualizado: PaqueteDetalleResponse | null = null;
    try {
      const id = this.paqueteId();
      if (id) {
        const { destinoId, salidas, ...datos } = solicitud;
        paqueteActualizado = await firstValueFrom(this.repo.actualizar(id, datos, this.imagenArchivo()));
        this.estadoActual.set(paqueteActualizado.estado);
        this.salidasExistentes.set(paqueteActualizado.salidas ?? []);

        // Si el paquete está PUBLICADO y se agregaron salidas nuevas, se registran una por una en su endpoint dedicado.
        while (this.puedeAgregarSalidas() && this.salidasArray.length > 0) {
          const item = this.salidasArray.at(0).getRawValue();
          const nuevaSalida = await firstValueFrom(this.repo.agregarSalida(id, {
            fechaSalida: String(item['fechaSalida']),
            cuposTotales: Number(item['cuposTotales'])
          }));
          // Movemos la salida creada a la lista de solo lectura para evitar duplicados si falla una posterior.
          const actualizadas = [...this.salidasExistentes(), nuevaSalida]
            .sort((a, b) => a.fechaSalida.localeCompare(b.fechaSalida));
          this.salidasExistentes.set(actualizadas);
          this.salidasArray.removeAt(0);
          paqueteActualizado = { ...paqueteActualizado, salidas: actualizadas };
        }

        this.cerrarSinConfirmar();
        this.actualizado.emit(paqueteActualizado);
      } else {
        const creado = await firstValueFrom(this.repo.crear(solicitud, this.imagenArchivo()!));
        this.cerrarSinConfirmar();
        this.creado.emit(creado);
      }
    } catch (error) {
      const fallback = paqueteActualizado
        ? 'Los datos del paquete se guardaron, pero no pudimos registrar la nueva disponibilidad.'
        : 'No pudimos guardar el paquete. Revisa los datos ingresados.';
      this.error.set(mensajeErrorApi(error, fallback));
      this.erroresCampos.set(extraerErroresCampos(error));
      if (paqueteActualizado) this.paso.set(3);
    } finally {
      this.guardando.set(false);
    }
  }

  async confirmarSalida(): Promise<boolean> {
    if (this.guardando() || this.cerrando) return false;
    const modal = this.dialog().nativeElement;
    if (!modal.open) return true;
    if (this.form.dirty || this.imagenArchivo() !== null) {
      this.cerrando = true;
      modal.close();
      try {
        const confirmar = await this.alertas.confirmar(
          this.editando() ? '¿Descartar esta edición?' : '¿Descartar el nuevo paquete?',
          this.editando() ? 'Los cambios no guardados del paquete se perderán.' : 'Los datos cargados en el asistente se perderán.',
          'Descartar'
        );
        if (!confirmar) { modal.showModal(); return false; }
      } finally {
        this.cerrando = false;
      }
    }
    this.cerrarSinConfirmar();
    return true;
  }

  async cerrar(event?: Event) {
    event?.preventDefault();
    await this.confirmarSalida();
  }

  private validarPaso1(): boolean {
    const controles = ['nombre', 'subtitulo', 'descripcion', 'destinoId', 'precio', 'duracionDias'] as const;
    for (const c of controles) this.form.controls[c].markAsTouched();
    const errImg = this.editando() && !this.imagenArchivo() ? null : validarArchivoImagen(this.imagenArchivo(), 'la imagen principal');
    this.errorImagen.set(errImg ?? '');
    const dias = Number(this.form.controls.duracionDias.value);
    if (!Number.isInteger(dias) || dias < 1 || dias !== this.itinerarioArray.length) {
      this.form.controls.duracionDias.setErrors({ duracion: true });
      return false;
    }
    return !controles.some(c => this.form.controls[c].invalid) && !errImg;
  }

  private validarPaso2(): boolean {
    this.itinerarioArray.markAllAsTouched();
    const sinServicios = this.serviciosSeleccionados().length === 0;
    this.errorServicios.set(sinServicios ? 'Selecciona al menos un servicio con proveedor.' : '');
    return !sinServicios && this.itinerarioArray.valid;
  }

  private validarPaso3(): boolean {
    if (this.editando() && this.salidasArray.length === 0) {
      this.errorSalidas.set('');
      return true;
    }
    if (this.editando() && !this.puedeAgregarSalidas()) {
      this.errorSalidas.set('Solo se pueden agregar nuevas disponibilidades a paquetes publicados.');
      return false;
    }
    this.salidasArray.markAllAsTouched();
    const min = this.fechaMinima();
    // En edición impedimos duplicar fechas también contra las salidas ya registradas en el paquete.
    const fechasExistentes = new Set(this.editando() ? this.salidasExistentes().map(s => s.fechaSalida) : []);
    const fechas = new Set<string>();
    for (const grupo of this.salidasArray.controls) {
      const fecha = String(grupo.get('fechaSalida')?.value ?? '');
      const cupos = Number(grupo.get('cuposTotales')?.value ?? 0);
      if (!fecha || fecha < min) {
        this.errorSalidas.set(`Todas las fechas de salida deben ser desde ${min} en adelante.`);
        return false;
      }
      if (fechasExistentes.has(fecha)) {
        this.errorSalidas.set('Esa fecha ya está registrada en la disponibilidad actual del paquete.');
        return false;
      }
      if (fechas.has(fecha)) {
        this.errorSalidas.set('No puedes repetir la misma fecha de disponibilidad dentro del paquete.');
        return false;
      }
      if (!Number.isInteger(cupos) || cupos <= 0) {
        this.errorSalidas.set('Cada disponibilidad debe tener al menos 1 cupo.');
        return false;
      }
      fechas.add(fecha);
    }
    this.errorSalidas.set('');
    return this.salidasArray.length > 0 && this.salidasArray.valid;
  }

  private sincronizarItinerario(dias: number) {
    const actuales = this.itinerarioArray.controls.map(c => String(c.get('descripcion')?.value ?? ''));
    this.itinerarioArray.clear({ emitEvent: false });
    for (let i = 0; i < dias; i++) {
      this.itinerarioArray.push(this.fb.group({
        numeroDia: [i + 1],
        descripcion: [actuales[i] ?? '', [Validators.required, Validators.pattern(/\S/)]]
      }), { emitEvent: false });
    }
  }

  private reiniciarFormulario() {
    this.paso.set(1);
    this.error.set('');
    this.erroresCampos.set({});
    this.errorServicios.set('');
    this.errorSalidas.set('');
    this.errorImagen.set('');
    this.serviciosSeleccionados.set([]);
    this.limpiarPreview();
    this.imagenArchivo.set(null);
    this.paqueteId.set(null);
    this.estadoActual.set(null);
    this.salidasExistentes.set([]);
    this.serviciosInactivos.set([]);
    this.form.controls.duracionDias.enable({ emitEvent: false });
    this.diasActuales.set(1);
    this.form.reset({ nombre: '', subtitulo: '', descripcion: '', destinoId: '', precio: 100, duracionDias: 1 }, { emitEvent: false });
    this.sincronizarItinerario(1);
    this.salidasArray.clear({ emitEvent: false });
    this.salidasArray.push(this.fb.group({
      fechaSalida: [this.fechaMinima(), Validators.required],
      cuposTotales: [10, [Validators.required, Validators.min(1), Validators.pattern(/^\d+$/)]]
    }), { emitEvent: false });
    this.form.markAsPristine();
  }

  private limpiarPreview() {
    const actual = this.imagenPreview();
    if (actual) {
      URL.revokeObjectURL(actual);
      this.imagenPreview.set(null);
    }
  }

  private cerrarSinConfirmar() {
    this.consulta?.unsubscribe();
    const modal = this.dialog().nativeElement;
    if (modal.open) modal.close();
    this.reiniciarFormulario();
  }
}
