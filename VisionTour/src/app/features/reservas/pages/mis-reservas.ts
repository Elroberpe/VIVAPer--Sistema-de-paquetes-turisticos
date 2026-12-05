import { Component, computed, inject } from '@angular/core';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { toSignal } from '@angular/core/rxjs-interop';
import { BehaviorSubject, catchError, combineLatest, map, of, startWith, switchMap, tap } from 'rxjs';
import { ReservasRepository } from '../data-access/reservas.repository';
import { ReservasPaginaResponse } from '../models/reserva';
import {
  ETIQUETAS_ESTADO_PAGO,
  ETIQUETAS_ESTADO_RESERVA,
  claseEstadoPago,
  claseEstadoReserva
} from '../models/reserva-presentacion';
import { mensajeErrorApi } from '../../../core/http/api-error';
import { ImagenPaqueteReserva } from '../components/imagen-paquete-reserva';

const tamanoPagina = 10;
const paginaVacia: ReservasPaginaResponse = { content: [], page: 0, size: tamanoPagina, totalElements: 0, totalPages: 0 };
const estadoInicial = { cargando: true, error: '', datos: paginaVacia };

@Component({
  selector: 'vp-mis-reservas',
  imports: [RouterLink, CurrencyPipe, DatePipe, ImagenPaqueteReserva],
  templateUrl: './mis-reservas.html',
  styleUrl: './mis-reservas.css'
})
export class MisReservas {
  private readonly repo = inject(ReservasRepository);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly recarga = new BehaviorSubject<void>(undefined);

  readonly etiquetasReserva = ETIQUETAS_ESTADO_RESERVA;
  readonly etiquetasPago = ETIQUETAS_ESTADO_PAGO;
  readonly claseReserva = claseEstadoReserva;
  readonly clasePago = claseEstadoPago;

  readonly fuente = toSignal(combineLatest([this.route.queryParamMap, this.recarga]).pipe(
    switchMap(([params]) => {
      const pagina = Number(params.get('pagina') ?? 1);
      const page = Number.isSafeInteger(pagina) && pagina >= 1 ? pagina - 1 : 0;
      return this.repo.listarMisReservas(page, tamanoPagina).pipe(
        tap(datos => {
          if (datos.page > 0 && datos.page >= datos.totalPages) void this.irPagina(Math.max(0, datos.totalPages - 1), true);
        }),
        map(datos => ({ cargando: false, error: '', datos })),
        catchError(error => of({ cargando: false, error: mensajeErrorApi(error, 'No pudimos cargar tus reservas.'), datos: paginaVacia })),
        startWith(estadoInicial)
      );
    })
  ), { initialValue: estadoInicial });

  readonly inicio = computed(() => this.fuente().datos.content.length ? this.fuente().datos.page * this.fuente().datos.size + 1 : 0);
  readonly fin = computed(() => this.inicio() ? this.inicio() + this.fuente().datos.content.length - 1 : 0);

  irPagina(page: number, replaceUrl = false) {
    return this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { pagina: page > 0 ? page + 1 : null },
      queryParamsHandling: 'merge',
      replaceUrl
    });
  }

  reintentar() { this.recarga.next(); }
}
