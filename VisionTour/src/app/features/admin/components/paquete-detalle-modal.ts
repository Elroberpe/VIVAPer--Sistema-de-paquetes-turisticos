import { Component, DestroyRef, ElementRef, inject, output, signal, viewChild } from '@angular/core';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subscription, firstValueFrom } from 'rxjs';
import { AlertasService } from '../../../core/services/alertas.service';
import { AuthSessionService } from '../../../core/auth/auth-session.service';
import { mensajeErrorApi } from '../../../core/http/api-error';
import { PaquetesRepository } from '../../paquetes/data-access/paquetes.repository';
import { EstadoPaquete, PaqueteDetalleResponse } from '../../paquetes/models/paquete-api';

@Component({
  selector: 'vp-paquete-detalle-modal',
  imports: [CurrencyPipe, DatePipe],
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

  readonly cambiando = signal(false);
  readonly errorAccion = signal('');

  constructor() {
    this.destroyRef.onDestroy(() => this.limpiarImagen());
  }

  abrir(id: number) {
    if (!Number.isInteger(id) || id <= 0 || !this.auth.esAdministrador()) return;
    this.idActual = id;
    this.seccion.set('general');
    this.error.set('');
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
    if (!['ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(event.key) || this.cambiando()) return;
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

  // Cambia el estado del paquete entre PUBLICADO e INACTIVO desde el modal de detalle.
  async cambiarEstado() {
    const p = this.paquete();
    if (!p || (p.estado !== 'PUBLICADO' && p.estado !== 'INACTIVO') || this.cambiando()) return;
    const activar = p.estado === 'INACTIVO';
    const estadoObjetivo: EstadoPaquete = activar ? 'PUBLICADO' : 'INACTIVO';
    const accion = activar ? 'Activar' : 'Desactivar';
    const detalleConfirmacion = activar
      ? 'Volverá a aparecer en el catálogo público y admitirá nuevas reservas según sus salidas vigentes.'
      : 'Dejará de aparecer en el catálogo público y no admitirá nuevas reservas, pero conservará las reservas existentes.';

    this.errorAccion.set('');

    const modal = this.dialog().nativeElement;
    modal.close();
    const confirmado = await this.alertas.confirmar(
      `¿${accion} el paquete "${p.nombre}"?`,
      detalleConfirmacion,
      `${accion} paquete`
    );
    modal.showModal();
    if (!confirmado) return;

    this.cambiando.set(true);
    try {
      const actualizado = await firstValueFrom(this.repo.cambiarEstado(p.id, estadoObjetivo));
      this.paquete.set(actualizado);
      this.actualizado.emit();
    } catch (error) {
      this.errorAccion.set(mensajeErrorApi(error, `No pudimos ${accion.toLowerCase()} el paquete.`));
    } finally {
      this.cambiando.set(false);
    }
  }

  async confirmarSalida(): Promise<boolean> {
    if (this.cambiando()) return false;
    if (!this.dialog().nativeElement.open) return true;
    this.cerrar();
    return true;
  }

  cerrar(event?: Event) {
    event?.preventDefault();
    if (this.cambiando()) return;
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
