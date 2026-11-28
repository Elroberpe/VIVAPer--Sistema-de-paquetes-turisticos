import { Component, computed, effect, inject, signal } from '@angular/core';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { toSignal } from '@angular/core/rxjs-interop';
import { BehaviorSubject, catchError, combineLatest, map, of, startWith, switchMap } from 'rxjs';
import { AuthSessionService } from '../../../core/auth/auth-session.service';
import { mensajeErrorApi } from '../../../core/http/api-error';
import { PaquetesRepository } from '../data-access/paquetes.repository';
import { PaqueteDetallePublicoResponse, SalidaProgramadaResponse } from '../models/paquete-api';

const estadoInicial = {
  cargando: true,
  error: '',
  noDisponible: false,
  paquete: null as PaqueteDetallePublicoResponse | null
};

@Component({
  selector: 'vp-detalle',
  imports: [RouterLink, CurrencyPipe, DatePipe, ReactiveFormsModule],
  templateUrl: './detalle.html',
  styleUrl: './detalle.css'
})
export class Detalle {
  private readonly route = inject(ActivatedRoute);
  private readonly repo = inject(PaquetesRepository);
  private readonly router = inject(Router);
  private readonly recarga = new BehaviorSubject<void>(undefined);

  readonly auth = inject(AuthSessionService);
  readonly contexto = toSignal(this.route.queryParams, { initialValue: this.route.snapshot.queryParams });

  readonly imagenFallida = signal(false);
  readonly seccion = signal<'itinerario' | 'servicios' | 'salidas'>('salidas');
  readonly secciones = [
    { id: 'salidas', titulo: 'Salidas disponibles', icono: 'bi-calendar2-check' },
    { id: 'itinerario', titulo: 'Itinerario', icono: 'bi-calendar2-week' },
    { id: 'servicios', titulo: 'Servicios incluidos', icono: 'bi-layers' }
  ] as const;
  readonly salidaSeleccionadaId = signal<number | null>(null);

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
    cantidadPersonas: [1, [Validators.required, Validators.min(1), Validators.pattern(/^[0-9]+$/)]]
  });

  private readonly valores = toSignal(this.form.valueChanges, { initialValue: this.form.getRawValue() });

  readonly salidaSeleccionada = computed(() => {
    const salidas = this.estado().paquete?.salidas ?? [];
    const id = this.salidaSeleccionadaId();
    return salidas.find(s => s.id === id && s.permiteReservar) ?? null;
  });

  readonly totalCalculado = computed(() => {
    const precio = this.estado().paquete?.precio ?? 0;
    const personas = Number(this.valores().cantidadPersonas ?? 0);
    return Number.isSafeInteger(personas) && personas > 0 ? precio * personas : 0;
  });

  constructor() {
    const salidaId = Number(this.route.snapshot.queryParamMap.get('salidaId'));
    const personas = Number(this.route.snapshot.queryParamMap.get('personas'));
    if (Number.isSafeInteger(salidaId) && salidaId > 0) this.salidaSeleccionadaId.set(salidaId);
    if (Number.isSafeInteger(personas) && personas > 0) this.form.controls.cantidadPersonas.setValue(personas);

    effect(() => {
      const paquete = this.estado().paquete;
      this.imagenFallida.set(false);
      if (!paquete) {
        this.salidaSeleccionadaId.set(null);
        return;
      }
      const actualId = this.salidaSeleccionadaId() ?? Number(this.route.snapshot.queryParamMap.get('salidaId'));
      const sigueDisponible = paquete.salidas.some(s => s.id === actualId && s.permiteReservar);
      this.salidaSeleccionadaId.set(sigueDisponible ? actualId : paquete.salidas.find(s => s.permiteReservar)?.id ?? null);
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
    if (!salida.permiteReservar) return;
    this.salidaSeleccionadaId.set(salida.id);
  }

  seleccionarSalidaPorId(valor: string) {
    const salida = this.estado().paquete?.salidas.find(s => s.id === Number(valor));
    if (salida) this.seleccionarSalida(salida);
  }

  continuarReserva() {
    this.form.markAllAsTouched();
    const paquete = this.estado().paquete;
    const salida = this.salidaSeleccionada();
    const personas = this.form.controls.cantidadPersonas.value;
    if (!this.auth.esCliente() || !paquete || !salida || this.form.invalid || !Number.isSafeInteger(personas) || personas > salida.cuposDisponibles) return;
    void this.router.navigate(['/paquetes', paquete.id, 'reservar'], { queryParams: { salidaId: salida.id, personas } });
  }

  reintentar() {
    this.recarga.next();
  }
}
