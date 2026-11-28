import { Component, DestroyRef, ElementRef, inject, output, signal, viewChild } from '@angular/core';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subscription, firstValueFrom } from 'rxjs';
import { AlertasService } from '../../../core/services/alertas.service';
import { AuthSessionService } from '../../../core/auth/auth-session.service';
import { mensajeErrorApi } from '../../../core/http/api-error';
import { PaquetesRepository } from '../../paquetes/data-access/paquetes.repository';
import { PaqueteDetalleResponse } from '../../paquetes/models/paquete-api';
import { fechaMinimaSalidaLima } from './paquete-crear-modal';

@Component({
  selector: 'vp-paquete-detalle-modal',
  imports: [CurrencyPipe, DatePipe, ReactiveFormsModule],
  templateUrl: './paquete-detalle-modal.html',
  styleUrls: ['../pages/gestion.css', '../pages/paquetes/paquetes.css']
})
export class PaqueteDetalleModal {
  private readonly repo = inject(PaquetesRepository);
  private readonly alertas = inject(AlertasService);
  private readonly auth = inject(AuthSessionService);
  private readonly destroyRef = inject(DestroyRef);

  private consulta?: Subscription;
  private consultaImagen?: Subscription;
  private idActual?: number;

  readonly actualizado = output<void>();
  readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('modal');

  readonly paquete = signal<PaqueteDetalleResponse | null>(null);
  readonly seccion = signal<'general' | 'itinerario' | 'servicios' | 'disponibilidad'>('general');
  readonly secciones = [
    { id: 'general', titulo: 'Info general', icono: 'bi-info-circle' },
    { id: 'itinerario', titulo: 'Itinerario', icono: 'bi-calendar2-week' },
    { id: 'servicios', titulo: 'Servicios', icono: 'bi-layers' },
    { id: 'disponibilidad', titulo: 'Disponibilidad', icono: 'bi-calendar2-check' }
  ] as const;
  readonly imagenUrl = signal<string | null>(null);
  readonly cargando = signal(false);
  readonly error = signal('');
  readonly fechaMinima = signal(fechaMinimaSalidaLima());

  readonly agregandoSalida = signal(false);
  readonly errorSalida = signal('');
  readonly desactivando = signal(false);
  readonly errorAccion = signal('');

  readonly salidaForm = inject(FormBuilder).nonNullable.group({
    fechaSalida: [this.fechaMinima(), Validators.required],
    cuposTotales: [10, [Validators.required, Validators.min(1), Validators.pattern(/^\d+$/)]]
  });

  constructor() {
    this.destroyRef.onDestroy(() => this.limpiarImagen());
  }

  abrir(id: number) {
    if (!Number.isInteger(id) || id <= 0 || !this.auth.esAdministrador()) return;
    this.idActual = id;
    this.seccion.set('general');
    this.fechaMinima.set(fechaMinimaSalidaLima());
    this.salidaForm.reset({ fechaSalida: this.fechaMinima(), cuposTotales: 10 });
    this.error.set('');
    this.errorSalida.set('');
    this.errorAccion.set('');
    this.paquete.set(null);
    this.limpiarImagen();
    if (!this.dialog().nativeElement.open) this.dialog().nativeElement.showModal();
    this.cargar();
  }

  cargar() {
    if (!this.idActual) return;
    this.consulta?.unsubscribe();
    this.consultaImagen?.unsubscribe();
    this.cargando.set(true);
    this.error.set('');

    this.consulta = this.repo.detalleAdmin(this.idActual).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: detalle => {
        this.paquete.set(detalle);
        this.cargando.set(false);
        this.cargarImagen(detalle.id);
      },
      error: error => {
        this.error.set(mensajeErrorApi(error, 'No pudimos cargar el detalle del paquete.'));
        this.cargando.set(false);
      }
    });
  }

  navegarSecciones(event: KeyboardEvent) {
    if (!['ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(event.key) || this.agregandoSalida() || this.desactivando()) return;
    event.preventDefault();
    const actual = this.secciones.findIndex(s => s.id === this.seccion());
    const indice = event.key === 'Home' ? 0 : event.key === 'End' ? this.secciones.length - 1 : (actual + (event.key === 'ArrowRight' ? 1 : -1) + this.secciones.length) % this.secciones.length;
    this.seccion.set(this.secciones[indice].id);
    (event.currentTarget as HTMLElement).querySelector<HTMLButtonElement>(`#paquete-detalle-tab-${this.seccion()}`)?.focus();
  }

  private cargarImagen(id: number) {
    this.consultaImagen?.unsubscribe();
    this.consultaImagen = this.repo.obtenerImagenBlob(id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: blob => {
        this.limpiarImagen();
        this.imagenUrl.set(URL.createObjectURL(blob));
      },
      error: () => this.limpiarImagen()
    });
  }

  async agregarSalida() {
    const p = this.paquete();
    if (!p || p.estado !== 'PUBLICADO' || this.agregandoSalida()) return;
    this.errorSalida.set('');
    if (this.salidaForm.invalid) { this.salidaForm.markAllAsTouched(); return; }

    const { fechaSalida, cuposTotales } = this.salidaForm.getRawValue();
    if (fechaSalida < this.fechaMinima()) {
      this.errorSalida.set(`La fecha de salida debe ser desde ${this.fechaMinima()} en adelante.`);
      return;
    }
    if (p.salidas.some(s => s.fechaSalida === fechaSalida)) {
      this.errorSalida.set('Ya existe una salida registrada para esa fecha.');
      return;
    }

    this.agregandoSalida.set(true);
    try {
      const nueva = await firstValueFrom(this.repo.agregarSalida(p.id, { fechaSalida, cuposTotales: Number(cuposTotales) }));
      this.paquete.update(actual => actual ? { ...actual, salidas: [...actual.salidas, nueva].sort((a, b) => a.fechaSalida.localeCompare(b.fechaSalida)) } : actual);
      this.salidaForm.reset({ fechaSalida: this.fechaMinima(), cuposTotales: 10 });
      this.actualizado.emit();
    } catch (error) {
      this.errorSalida.set(mensajeErrorApi(error, 'No pudimos agregar la salida.'));
    } finally {
      this.agregandoSalida.set(false);
    }
  }

  async desactivar() {
    const p = this.paquete();
    if (!p || p.estado !== 'PUBLICADO' || this.desactivando()) return;
    this.errorAccion.set('');

    const modal = this.dialog().nativeElement;
    modal.close();
    const confirmado = await this.alertas.confirmar(
      `¿Desactivar el paquete "${p.nombre}"?`,
      'Dejará de aparecer en el catálogo público y no admitirá nuevas reservas, pero conservará las reservas existentes.',
      'Desactivar paquete'
    );
    modal.showModal();
    if (!confirmado) return;

    this.desactivando.set(true);
    try {
      const actualizado = await firstValueFrom(this.repo.cambiarEstado(p.id, 'INACTIVO'));
      this.paquete.set(actualizado);
      this.actualizado.emit();
    } catch (error) {
      this.errorAccion.set(mensajeErrorApi(error, 'No pudimos desactivar el paquete.'));
    } finally {
      this.desactivando.set(false);
    }
  }

  async confirmarSalida(): Promise<boolean> {
    if (this.agregandoSalida() || this.desactivando()) return false;
    if (!this.dialog().nativeElement.open) return true;
    this.cerrar();
    return true;
  }

  cerrar(event?: Event) {
    event?.preventDefault();
    if (this.agregandoSalida() || this.desactivando()) return;
    this.consulta?.unsubscribe();
    this.consultaImagen?.unsubscribe();
    this.limpiarImagen();
    const modal = this.dialog().nativeElement;
    if (modal.open) modal.close();
  }

  private limpiarImagen() {
    const actual = this.imagenUrl();
    if (actual) {
      URL.revokeObjectURL(actual);
      this.imagenUrl.set(null);
    }
  }
}
