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
import {
  ETIQUETAS_ESTADO_PAGO,
  ETIQUETAS_ESTADO_RESERVA,
  ETIQUETAS_METODO_PAGO,
  ETIQUETAS_RESULTADO_CIERRE,
  OPCIONES_METODO_PAGO,
  claseEstadoPago,
  claseEstadoReserva
} from '../models/reserva-presentacion';
import { mensajeErrorApi } from '../../../core/http/api-error';
import { validarArchivoImagen } from '../../../shared/validators/imagen-archivo';
import { ImagenPaqueteReserva } from '../components/imagen-paquete-reserva';
import { ServiciosIncluidos } from '../../paquetes/components/servicios-incluidos';
import { ItinerarioPaquete } from '../../paquetes/components/itinerario-paquete';

const estadoInicial = {
  cargando: true,
  error: '',
  noDisponible: false,
  reserva: null as ReservaDetalleResponse | null
};

@Component({
  selector: 'vp-detalle-reserva',
  imports: [RouterLink, CurrencyPipe, DatePipe, ReactiveFormsModule, ImagenPaqueteReserva, ServiciosIncluidos, ItinerarioPaquete],
  templateUrl: './detalle-reserva.html',
  styleUrl: './detalle-reserva.css'
})
export class DetalleReserva {
  private readonly route = inject(ActivatedRoute);
  private readonly repo = inject(ReservasRepository);
  private readonly pagosRepo = inject(PagosRepository);
  private readonly destroyRef = inject(DestroyRef);
  private readonly recarga = new BehaviorSubject<void>(undefined);

  readonly etiquetasReserva = ETIQUETAS_ESTADO_RESERVA;
  readonly etiquetasPago = ETIQUETAS_ESTADO_PAGO;
  readonly etiquetasMetodo = ETIQUETAS_METODO_PAGO;
  readonly etiquetasCierre = ETIQUETAS_RESULTADO_CIERRE;
  readonly metodosPago = OPCIONES_METODO_PAGO;
  readonly claseReserva = claseEstadoReserva;
  readonly clasePago = claseEstadoPago;

  readonly comprobanteUrl = signal<string | null>(null);
  readonly cargandoComprobante = signal(false);
  readonly errorCargaComprobante = signal('');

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
    // Garantiza liberar la URL temporal del Blob cuando se destruye el componente.
    this.destroyRef.onDestroy(() => this.liberarComprobanteUrl());

    effect(onCleanup => {
      const reserva = this.estado().reserva;
      if (!reserva) {
        this.liberarComprobanteUrl();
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
      onCleanup(() => sub.unsubscribe());
    });
  }

  private liberarComprobanteUrl() {
    const actual = this.comprobanteUrl();
    if (actual) {
      URL.revokeObjectURL(actual);
      this.comprobanteUrl.set(null);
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
