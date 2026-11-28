import { Component, computed, effect, inject, signal } from '@angular/core';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { toSignal } from '@angular/core/rxjs-interop';
import { BehaviorSubject, catchError, combineLatest, firstValueFrom, map, of, startWith, switchMap } from 'rxjs';
import { AuthSessionService } from '../../../core/auth/auth-session.service';
import { FavoritosService } from '../../../core/services/favoritos.service';
import { extraerCodigoError, mensajeErrorApi } from '../../../core/http/api-error';
import { validarArchivoImagen } from '../../../shared/validators/imagen-archivo';
import { PaquetesRepository } from '../data-access/paquetes.repository';
import { PaqueteDetallePublicoResponse, SalidaProgramadaResponse } from '../models/paquete-api';
import { ReservasRepository } from '../../reservas/data-access/reservas.repository';
import { CANAL_OFICIAL_AGENCIA, MetodoPago } from '../../reservas/models/reserva';
import { OPCIONES_METODO_PAGO } from '../../reservas/models/reserva-presentacion';

const estadoInicial = {
  cargando: true,
  error: '',
  noDisponible: false,
  paquete: null as PaqueteDetallePublicoResponse | null
};

const CODIGOS_CONFLICTO_RESERVA = new Set([
  'PRECIO_CAMBIADO',
  'CUPOS_INSUFICIENTES',
  'SALIDA_NO_ELEGIBLE',
  'PLAZO_RESERVA_CERRADO'
]);

@Component({
  selector: 'vp-detalle',
  imports: [RouterLink, CurrencyPipe, DatePipe, ReactiveFormsModule],
  templateUrl: './detalle.html',
  styleUrl: './detalle.css'
})
export class Detalle {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly repo = inject(PaquetesRepository);
  private readonly reservasRepo = inject(ReservasRepository);
  private readonly recarga = new BehaviorSubject<void>(undefined);

  readonly auth = inject(AuthSessionService);
  readonly favoritos = inject(FavoritosService);
  readonly canalAgencia = CANAL_OFICIAL_AGENCIA;
  readonly metodosPago = OPCIONES_METODO_PAGO;
  readonly contexto = toSignal(this.route.queryParams, { initialValue: this.route.snapshot.queryParams });

  readonly imagenFallida = signal(false);
  readonly seccion = signal<'itinerario' | 'servicios'>('itinerario');
  readonly secciones = [
    { id: 'itinerario', titulo: 'Itinerario', icono: 'bi-calendar2-week' },
    { id: 'servicios', titulo: 'Servicios incluidos', icono: 'bi-layers' }
  ] as const;
  readonly salidaSeleccionadaId = signal<number | null>(null);
  readonly comprobante = signal<File | null>(null);
  readonly errorComprobante = signal('');
  readonly enviandoReserva = signal(false);
  readonly errorReserva = signal('');
  readonly conflictoConPago = signal(false);

  readonly estado = toSignal(combineLatest([this.route.paramMap, this.recarga]).pipe(
    switchMap(([params]) => {
      const rawId = params.get('id') ?? '';
      const id = Number(rawId);
      if (!/^\d+$/.test(rawId) || !Number.isSafeInteger(id) || id <= 0) {
        return of({ ...estadoInicial, cargando: false, noDisponible: true });
      }
      return this.repo.detallePublico(id).pipe(
        map(paquete => ({ cargando: false, error: '', noDisponible: false, paquete })),
        catchError(error => {
          const noDisponible = error instanceof HttpErrorResponse && error.status === 404;
          return of({
            cargando: false,
            error: noDisponible ? '' : mensajeErrorApi(error, 'No pudimos cargar esta experiencia.'),
            noDisponible,
            paquete: null
          });
        }),
        startWith(estadoInicial)
      );
    })
  ), { initialValue: estadoInicial });

  readonly form = inject(FormBuilder).nonNullable.group({
    cantidadPersonas: [1, [Validators.required, Validators.min(1)]],
    metodoPago: ['YAPE' as MetodoPago, Validators.required]
  });

  private readonly valores = toSignal(this.form.valueChanges, { initialValue: this.form.getRawValue() });

  readonly salidaSeleccionada = computed(() => {
    const salidas = this.estado().paquete?.salidas ?? [];
    const id = this.salidaSeleccionadaId();
    return salidas.find(s => s.id === id && s.permiteReservar) ?? null;
  });

  readonly opcionesPersonas = computed(() => {
    const max = this.salidaSeleccionada()?.cuposDisponibles ?? 0;
    return Array.from({ length: max }, (_, i) => i + 1);
  });

  readonly totalCalculado = computed(() => {
    const precio = this.estado().paquete?.precio ?? 0;
    const personas = Number(this.valores().cantidadPersonas ?? 1);
    return Number.isFinite(personas) && personas > 0 ? precio * personas : 0;
  });

  constructor() {
    effect(() => {
      const paquete = this.estado().paquete;
      this.imagenFallida.set(false);
      if (!paquete) {
        this.salidaSeleccionadaId.set(null);
        return;
      }
      const actualId = this.salidaSeleccionadaId();
      const sigueDisponible = paquete.salidas.some(s => s.id === actualId && s.permiteReservar);
      if (!sigueDisponible) {
        const primera = paquete.salidas.find(s => s.permiteReservar);
        this.salidaSeleccionadaId.set(primera?.id ?? null);
      }
    });

    effect(() => {
      const salida = this.salidaSeleccionada();
      const actual = this.form.controls.cantidadPersonas.value;
      if (salida && actual > salida.cuposDisponibles) {
        this.form.controls.cantidadPersonas.setValue(Math.max(1, salida.cuposDisponibles));
      }
    });
  }

  navegarSecciones(event: KeyboardEvent) {
    if (!['ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(event.key)) return;
    event.preventDefault();
    const actual = this.secciones.findIndex(s => s.id === this.seccion());
    const indice = event.key === 'Home' ? 0 : event.key === 'End' ? this.secciones.length - 1 : (actual + (event.key === 'ArrowRight' ? 1 : -1) + this.secciones.length) % this.secciones.length;
    const seccion = this.secciones[indice].id;
    this.seccion.set(seccion);
    (event.currentTarget as HTMLElement).querySelector<HTMLButtonElement>(`#detalle-tab-${seccion}`)?.focus();
  }

  etiquetaSalida(salida: SalidaProgramadaResponse): string {
    if (salida.permiteReservar) return 'Disponible';
    if (salida.cuposDisponibles === 0) return 'Agotado';
    return 'Reservas cerradas';
  }

  claseBadgeSalida(salida: SalidaProgramadaResponse): string {
    if (salida.permiteReservar) return 'badge-disponible';
    if (salida.cuposDisponibles === 0) return 'badge-agotado';
    return 'badge-cerrada';
  }

  seleccionarSalida(salida: SalidaProgramadaResponse) {
    if (!salida.permiteReservar || this.enviandoReserva()) return;
    this.salidaSeleccionadaId.set(salida.id);
    this.errorReserva.set('');
    this.conflictoConPago.set(false);
  }

  archivoCambiado(event: Event) {
    const input = event.target as HTMLInputElement;
    const archivo = input.files?.[0] ?? null;
    this.comprobante.set(archivo);
    this.errorComprobante.set(validarArchivoImagen(archivo, 'el comprobante') ?? '');
  }

  reintentar() {
    this.recarga.next();
  }

  async enviarReserva() {
    if (this.enviandoReserva()) return;
    const paquete = this.estado().paquete;
    const salida = this.salidaSeleccionada();
    if (!paquete || !salida || !this.auth.esCliente()) return;

    this.errorReserva.set('');
    this.conflictoConPago.set(false);

    const errorArchivo = validarArchivoImagen(this.comprobante(), 'el comprobante');
    this.errorComprobante.set(errorArchivo ?? '');

    if (this.form.invalid || errorArchivo) {
      this.form.markAllAsTouched();
      return;
    }

    const { cantidadPersonas, metodoPago } = this.form.getRawValue();
    if (cantidadPersonas < 1 || cantidadPersonas > salida.cuposDisponibles) {
      this.form.controls.cantidadPersonas.setErrors({ max: true });
      return;
    }

    this.enviandoReserva.set(true);
    try {
      const reserva = await firstValueFrom(this.reservasRepo.crearReserva({
        salidaId: salida.id,
        cantidadPersonas,
        precioUnitarioConsultado: paquete.precio,
        metodoPago
      }, this.comprobante()!));
      await this.router.navigate(['/mis-reservas', reserva.id]);
    } catch (error) {
      if (error instanceof HttpErrorResponse && error.status === 409) {
        const codigo = extraerCodigoError(error);
        this.conflictoConPago.set(!codigo || CODIGOS_CONFLICTO_RESERVA.has(codigo));
        this.errorReserva.set(mensajeErrorApi(error, 'El precio o la disponibilidad de esta salida cambió antes de confirmar.'));
        // Refresca el detalle para mostrar el precio o cupos vigentes.
        this.reintentar();
      } else {
        this.errorReserva.set(mensajeErrorApi(error, 'No pudimos registrar tu reserva. Revisa los datos e inténtalo de nuevo.'));
      }
    } finally {
      this.enviandoReserva.set(false);
    }
  }
}
