import { Component, DestroyRef, effect, inject, signal } from '@angular/core';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { toSignal } from '@angular/core/rxjs-interop';
import { BehaviorSubject, catchError, combineLatest, firstValueFrom, map, of, startWith, switchMap } from 'rxjs';
import { ReservasRepository } from '../data-access/reservas.repository';
import { PagosRepository } from '../data-access/pagos.repository';
import { MetodoPago, ReservaDetalleResponse } from '../models/reserva';
import { ETIQUETAS_METODO_PAGO, OPCIONES_METODO_PAGO } from '../models/reserva-presentacion';
import { mensajeErrorApi } from '../../../core/http/api-error';
import { validarArchivoImagen } from '../../../shared/validators/imagen-archivo';
import { ReservaDetalleContenido } from '../components/reserva-detalle-contenido';

const estadoInicial = {
  cargando: true,
  error: '',
  noDisponible: false,
  reserva: null as ReservaDetalleResponse | null
};

@Component({
  selector: 'vp-detalle-reserva',
  imports: [CurrencyPipe, DatePipe, RouterLink, ReactiveFormsModule, ReservaDetalleContenido],
  templateUrl: './detalle-reserva.html',
  styleUrl: './detalle-reserva.css'
})
export class DetalleReserva {
  private readonly route = inject(ActivatedRoute);
  private readonly repo = inject(ReservasRepository);
  private readonly pagosRepo = inject(PagosRepository);
  private readonly destroyRef = inject(DestroyRef);
  private readonly recarga = new BehaviorSubject<void>(undefined);

  readonly metodosPago = OPCIONES_METODO_PAGO;
  readonly etiquetasMetodo = ETIQUETAS_METODO_PAGO;

  readonly comprobanteUrl = signal<string | null>(null);
  readonly cargandoComprobante = signal(false);
  readonly errorCargaComprobante = signal('');

  // Comprobante de devolución visible para el cliente únicamente cuando está COMPLETADA (#8b).
  readonly comprobanteDevolucionUrl = signal<string | null>(null);
  readonly cargandoComprobanteDevolucion = signal(false);
  readonly errorCargaComprobanteDevolucion = signal('');

  readonly nuevoArchivo = signal<File | null>(null);
  readonly errorArchivo = signal('');
  readonly reenviando = signal(false);
  readonly errorReenvio = signal('');
  readonly mensajeReenvio = signal('');

  readonly form = inject(FormBuilder).nonNullable.group({
    metodoPago: ['YAPE' as MetodoPago, Validators.required]
  });

  readonly estado = toSignal(combineLatest([this.route.paramMap, this.recarga]).pipe(
    switchMap(([params]) => {
      const rawId = params.get('id') ?? '';
      const id = Number(rawId);
      if (!/^\d+$/.test(rawId) || !Number.isSafeInteger(id) || id <= 0) {
        return of({ ...estadoInicial, cargando: false, noDisponible: true });
      }
      return this.repo.obtenerDetalle(id).pipe(
        map(reserva => ({ cargando: false, error: '', noDisponible: false, reserva })),
        catchError(error => {
          const noDisponible = error instanceof HttpErrorResponse && error.status === 404;
          return of({
            cargando: false,
            error: noDisponible ? '' : mensajeErrorApi(error, 'No pudimos cargar el detalle de la reserva.'),
            noDisponible,
            reserva: null
          });
        }),
        startWith(estadoInicial)
      );
    })
  ), { initialValue: estadoInicial });

  constructor() {
    // Garantiza liberar las URLs temporales de los Blobs cuando se destruye el componente.
    this.destroyRef.onDestroy(() => {
      this.liberarComprobanteUrl();
      this.liberarComprobanteDevolucionUrl();
    });

    effect(onCleanup => {
      const reserva = this.estado().reserva;
      if (!reserva) {
        this.liberarComprobanteUrl();
        this.liberarComprobanteDevolucionUrl();
        return;
      }
      this.form.controls.metodoPago.setValue(reserva.metodoPago);
      this.cargandoComprobante.set(true);
      this.errorCargaComprobante.set('');
      const sub = this.pagosRepo.obtenerComprobanteBlob(reserva.id).subscribe({
        next: blob => {
          this.liberarComprobanteUrl();
          this.comprobanteUrl.set(URL.createObjectURL(blob));
          this.cargandoComprobante.set(false);
        },
        error: () => {
          this.liberarComprobanteUrl();
          this.errorCargaComprobante.set('No pudimos cargar la imagen del comprobante actual.');
          this.cargandoComprobante.set(false);
        }
      });

      // Solo consultamos el comprobante de devolución si el backend expone una devolución COMPLETADA con archivo.
      let subDevolucion: { unsubscribe(): void } | undefined;
      if (reserva.devolucion?.estado === 'COMPLETADA' && reserva.devolucion.tieneComprobante) {
        this.cargandoComprobanteDevolucion.set(true);
        this.errorCargaComprobanteDevolucion.set('');
        subDevolucion = this.repo.obtenerComprobanteDevolucionBlob(reserva.id).subscribe({
          next: blob => {
            this.liberarComprobanteDevolucionUrl();
            this.comprobanteDevolucionUrl.set(URL.createObjectURL(blob));
            this.cargandoComprobanteDevolucion.set(false);
          },
          error: () => {
            this.liberarComprobanteDevolucionUrl();
            this.errorCargaComprobanteDevolucion.set('No pudimos cargar el comprobante de devolución.');
            this.cargandoComprobanteDevolucion.set(false);
          }
        });
      } else {
        this.liberarComprobanteDevolucionUrl();
        this.cargandoComprobanteDevolucion.set(false);
        this.errorCargaComprobanteDevolucion.set('');
      }

      onCleanup(() => {
        sub.unsubscribe();
        subDevolucion?.unsubscribe();
      });
    });
  }

  private liberarComprobanteUrl() {
    const actual = this.comprobanteUrl();
    if (actual) {
      URL.revokeObjectURL(actual);
      this.comprobanteUrl.set(null);
    }
  }

  private liberarComprobanteDevolucionUrl() {
    const actual = this.comprobanteDevolucionUrl();
    if (actual) {
      URL.revokeObjectURL(actual);
      this.comprobanteDevolucionUrl.set(null);
    }
  }

  archivoCambiado(event: Event) {
    const input = event.target as HTMLInputElement;
    const archivo = input.files?.[0] ?? null;
    this.nuevoArchivo.set(archivo);
    this.errorArchivo.set(validarArchivoImagen(archivo, 'el comprobante') ?? '');
  }

  reintentar() { this.recarga.next(); }

  async enviarNuevoComprobante() {
    const reserva = this.estado().reserva;
    if (!reserva || !reserva.permiteReenvio || this.reenviando()) return;

    this.errorReenvio.set('');
    this.mensajeReenvio.set('');
    const err = validarArchivoImagen(this.nuevoArchivo(), 'el comprobante');
    this.errorArchivo.set(err ?? '');
    if (this.form.invalid || err) return;

    this.reenviando.set(true);
    try {
      await firstValueFrom(this.pagosRepo.reenviarComprobante(
        reserva.id,
        this.form.controls.metodoPago.value,
        this.nuevoArchivo()!
      ));
      this.nuevoArchivo.set(null);
      this.mensajeReenvio.set('Comprobante reenviado correctamente. Nuestro equipo lo revisará pronto.');
      this.recarga.next();
    } catch (error) {
      this.errorReenvio.set(mensajeErrorApi(error, 'No pudimos reenviar el comprobante.'));
    } finally {
      this.reenviando.set(false);
    }
  }
}
