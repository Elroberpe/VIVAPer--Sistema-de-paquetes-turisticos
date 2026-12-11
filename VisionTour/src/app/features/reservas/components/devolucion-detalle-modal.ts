import { Component, DestroyRef, ElementRef, computed, effect, inject, input, signal, untracked, viewChild } from '@angular/core';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { Subscription } from 'rxjs';
import { ReservasRepository } from '../data-access/reservas.repository';
import { DevolucionAdminResponse, DevolucionResumenResponse } from '../models/reserva';
import { ETIQUETAS_CUENTA_RECEPTORA, ETIQUETAS_METODO_PAGO } from '../models/reserva-presentacion';

/**
 * Modal reutilizable de solo lectura para consultar una devolución completada y su comprobante.
 * Comparte diseño entre cliente y admin, ocultando datos bancarios internos cuando esAdmin = false.
 */
@Component({
  selector: 'vp-devolucion-detalle-modal',
  imports: [CurrencyPipe, DatePipe],
  templateUrl: './devolucion-detalle-modal.html',
  styleUrl: './devolucion-detalle-modal.css'
})
export class DevolucionDetalleModal {
  private readonly reservasRepo = inject(ReservasRepository);
  private readonly destroyRef = inject(DestroyRef);
  private readonly dialog = viewChild<ElementRef<HTMLDialogElement>>('dialog');
  private subComprobante?: Subscription;

  readonly reservaId = input.required<number>();
  readonly devolucion = input<DevolucionResumenResponse | DevolucionAdminResponse | null>(null);
  readonly esAdmin = input(false);

  readonly etiquetasMetodo = ETIQUETAS_METODO_PAGO;
  readonly etiquetasCuenta = ETIQUETAS_CUENTA_RECEPTORA;

  readonly comprobanteUrl = signal<string | null>(null);
  readonly cargandoComprobante = signal(false);
  readonly errorComprobante = signal('');

  // Acceso tipado a campos exclusivos del administrador (nulos en vista cliente).
  readonly devolucionAdmin = computed<DevolucionAdminResponse | null>(() => {
    const dev = this.devolucion();
    return this.esAdmin() && dev && 'fechaSolicitud' in dev ? dev : null;
  });

  constructor() {
    this.destroyRef.onDestroy(() => {
      this.subComprobante?.unsubscribe();
      this.liberarComprobante();
    });

    // Al cambiar de reserva o devolución limpiamos cualquier comprobante cargado previamente.
    effect(() => {
      this.reservaId();
      this.devolucion();
      untracked(() => {
        this.subComprobante?.unsubscribe();
        this.liberarComprobante();
        this.cargandoComprobante.set(false);
        this.errorComprobante.set('');
      });
    });
  }

  abrir() {
    const dev = this.devolucion();
    if (!dev || dev.estado !== 'COMPLETADA') return;

    const modal = this.dialog()?.nativeElement;
    if (modal) {
      if (typeof modal.showModal === 'function') {
        if (!modal.open) modal.showModal();
      } else {
        modal.setAttribute('open', '');
      }
    }

    // Descarga el comprobante privado bajo demanda la primera vez que se abre el modal.
    if (dev.tieneComprobante && !this.comprobanteUrl() && !this.cargandoComprobante()) {
      this.cargarComprobante();
    }
  }

  cerrar() {
    const modal = this.dialog()?.nativeElement;
    if (!modal) return;
    if (typeof modal.close === 'function') {
      if (modal.open) modal.close();
    } else {
      modal.removeAttribute('open');
    }
  }

  onCancel(event: Event) {
    event.preventDefault();
    this.cerrar();
  }

  cargarComprobante() {
    this.subComprobante?.unsubscribe();
    this.cargandoComprobante.set(true);
    this.errorComprobante.set('');
    this.subComprobante = this.reservasRepo.obtenerComprobanteDevolucionBlob(this.reservaId()).subscribe({
      next: blob => {
        this.liberarComprobante();
        this.comprobanteUrl.set(URL.createObjectURL(blob));
        this.cargandoComprobante.set(false);
      },
      error: () => {
        this.liberarComprobante();
        this.errorComprobante.set('No pudimos cargar el comprobante de devolución.');
        this.cargandoComprobante.set(false);
      }
    });
  }

  private liberarComprobante() {
    const actual = this.comprobanteUrl();
    if (actual) {
      URL.revokeObjectURL(actual);
      this.comprobanteUrl.set(null);
    }
  }
}
