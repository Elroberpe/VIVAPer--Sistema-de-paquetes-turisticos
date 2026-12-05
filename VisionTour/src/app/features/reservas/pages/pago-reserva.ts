import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { toSignal } from '@angular/core/rxjs-interop';
import { BehaviorSubject, catchError, combineLatest, firstValueFrom, map, of, startWith, switchMap } from 'rxjs';
import { extraerErroresCampos, mensajeErrorApi } from '../../../core/http/api-error';
import { validarArchivoImagen } from '../../../shared/validators/imagen-archivo';
import { PaquetesRepository } from '../../paquetes/data-access/paquetes.repository';
import { PaqueteDetallePublicoResponse } from '../../paquetes/models/paquete-api';
import { ReservasRepository } from '../data-access/reservas.repository';
import { DATOS_PAGO } from '../models/datos-pago';
import { MetodoPago } from '../models/reserva';
import { OPCIONES_METODO_PAGO } from '../models/reserva-presentacion';

const estadoInicial = {
  cargando: true,
  error: '',
  noDisponible: false,
  paquete: null as PaqueteDetallePublicoResponse | null,
  salidaId: 0,
  personas: 0
};

function enteroPositivo(valor: string | null): number {
  if (!valor || !/^\d+$/.test(valor)) return 0;
  const numero = Number(valor);
  return Number.isSafeInteger(numero) && numero > 0 ? numero : 0;
}

@Component({
  selector: 'vp-pago-reserva',
  imports: [RouterLink, CurrencyPipe, DatePipe, ReactiveFormsModule],
  templateUrl: './pago-reserva.html',
  styleUrl: './pago-reserva.css'
})
export class PagoReserva {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly paquetesRepo = inject(PaquetesRepository);
  private readonly reservasRepo = inject(ReservasRepository);
  private readonly destroyRef = inject(DestroyRef);
  private readonly recarga = new BehaviorSubject<void>(undefined);

  readonly metodos = OPCIONES_METODO_PAGO;
  readonly iconos: Record<MetodoPago, string> = { YAPE: 'bi-phone', PLIN: 'bi-wallet2', TRANSFERENCIA: 'bi-bank' };
  readonly form = inject(FormBuilder).nonNullable.group({ metodoPago: ['YAPE' as MetodoPago, Validators.required] });
  private readonly metodo = toSignal(this.form.controls.metodoPago.valueChanges, { initialValue: this.form.controls.metodoPago.value });
  readonly datosPago = computed(() => DATOS_PAGO[this.metodo()]);
  readonly archivo = signal<File | null>(null);
  readonly comprobanteUrl = signal<string | null>(null);
  readonly errorArchivo = signal('');
  readonly errorEnvio = signal('');
  readonly mensajeCopia = signal('');
  readonly enviando = signal(false);
  readonly envioBloqueado = signal(false);
  readonly reservaCreadaId = signal<number | null>(null);
  readonly imagenFallida = signal(false);

  readonly estado = toSignal(combineLatest([this.route.paramMap, this.route.queryParamMap, this.recarga]).pipe(
    switchMap(([params, query]) => {
      const id = enteroPositivo(params.get('id'));
      const salidaId = enteroPositivo(query.get('salidaId'));
      const personas = enteroPositivo(query.get('personas'));
      if (!id || !salidaId || !personas) return of({ ...estadoInicial, cargando: false, noDisponible: true });
      return this.paquetesRepo.detallePublico(id).pipe(
        map(paquete => ({ cargando: false, error: '', noDisponible: false, paquete, salidaId, personas })),
        catchError(error => of({
          ...estadoInicial,
          cargando: false,
          noDisponible: error instanceof HttpErrorResponse && error.status === 404,
          error: error instanceof HttpErrorResponse && error.status === 404 ? '' : mensajeErrorApi(error, 'No pudimos cargar los datos de tu viaje.')
        })),
        startWith(estadoInicial)
      );
    })
  ), { initialValue: estadoInicial });

  readonly salida = computed(() => this.estado().paquete?.salidas.find(s => s.id === this.estado().salidaId) ?? null);
  readonly seleccionValida = computed(() => !!this.salida()?.permiteReservar && this.estado().personas <= this.salida()!.cuposDisponibles);
  readonly total = computed(() => (this.estado().paquete?.precio ?? 0) * this.estado().personas);
  readonly paqueteId = computed(() => this.estado().paquete?.id ?? enteroPositivo(this.route.snapshot.paramMap.get('id')));
  readonly volverParametros = computed(() => ({ salidaId: this.estado().salidaId, personas: this.estado().personas }));

  constructor() {
    this.destroyRef.onDestroy(() => this.liberarVistaPrevia());
  }

  reintentar() { this.recarga.next(); }

  archivoCambiado(event: Event) {
    const input = event.target as HTMLInputElement;
    this.seleccionarArchivo(input.files?.[0] ?? null);
    input.value = '';
  }

  soltarArchivo(event: DragEvent) {
    event.preventDefault();
    if (this.enviando() || this.envioBloqueado() || this.reservaCreadaId()) return;
    if (event.dataTransfer?.files.length !== 1) {
      this.quitarArchivo();
      this.errorArchivo.set('Selecciona un solo comprobante.');
      return;
    }
    this.seleccionarArchivo(event.dataTransfer.files[0]);
  }

  private seleccionarArchivo(archivo: File | null) {
    if (this.enviando() || this.envioBloqueado() || this.reservaCreadaId()) return;
    this.quitarArchivo();
    const error = validarArchivoImagen(archivo, 'el comprobante');
    this.errorArchivo.set(error ?? '');
    if (error || !archivo) return;
    this.archivo.set(archivo);
    this.comprobanteUrl.set(URL.createObjectURL(archivo));
  }

  quitarArchivo() {
    if (this.enviando()) return;
    this.liberarVistaPrevia();
    this.archivo.set(null);
    this.errorArchivo.set('');
  }

  private liberarVistaPrevia() {
    const url = this.comprobanteUrl();
    if (url) URL.revokeObjectURL(url);
    this.comprobanteUrl.set(null);
  }

  async copiar(valor: string) {
    try {
      await navigator.clipboard.writeText(valor);
      this.mensajeCopia.set('Dato copiado.');
    } catch {
      this.mensajeCopia.set('No pudimos copiarlo. Puedes seleccionar el dato y copiarlo manualmente.');
    }
  }

  async enviarComprobante() {
    if (this.enviando() || this.envioBloqueado() || this.reservaCreadaId() || !this.seleccionValida()) return;
    this.form.markAllAsTouched();
    const error = validarArchivoImagen(this.archivo(), 'el comprobante');
    this.errorArchivo.set(error ?? '');
    if (this.form.invalid || error || !this.metodos.some(m => m.valor === this.form.controls.metodoPago.value)) return;
    const paquete = this.estado().paquete!;
    this.errorEnvio.set('');
    this.enviando.set(true);
    try {
      const reserva = await firstValueFrom(this.reservasRepo.crearReserva({
        salidaId: this.salida()!.id,
        cantidadPersonas: this.estado().personas,
        precioUnitarioConsultado: paquete.precio,
        metodoPago: this.form.controls.metodoPago.value
      }, this.archivo()!));
      this.reservaCreadaId.set(reserva.id);
    } catch (error) {
      const errores = Object.values(extraerErroresCampos(error));
      this.errorEnvio.set(errores.join(' ') || mensajeErrorApi(error, 'No pudimos registrar tu reserva.'));
      // Un conflicto requiere revisar la selección; un fallo de conexión o del servidor puede tener resultado incierto.
      if (error instanceof HttpErrorResponse && (error.status === 409 || error.status === 0 || error.status >= 500)) this.envioBloqueado.set(true);
    } finally {
      this.enviando.set(false);
    }
    const id = this.reservaCreadaId();
    if (id && !this.destroyRef.destroyed) await this.router.navigate(['/mis-reservas', id]);
  }
}
