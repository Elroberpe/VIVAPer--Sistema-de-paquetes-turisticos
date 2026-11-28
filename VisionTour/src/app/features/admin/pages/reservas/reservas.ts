import { Component, computed, inject, viewChild } from '@angular/core';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { ActivatedRoute, ParamMap, Router } from '@angular/router';
import { toSignal } from '@angular/core/rxjs-interop';
import { BehaviorSubject, catchError, combineLatest, map, of, startWith, switchMap, tap } from 'rxjs';
import { mensajeErrorApi } from '../../../../core/http/api-error';
import { ReservasRepository } from '../../../reservas/data-access/reservas.repository';
import { EstadoReserva, ReservasPaginaResponse } from '../../../reservas/models/reserva';
import {
  ETIQUETAS_ESTADO_PAGO,
  ETIQUETAS_ESTADO_RESERVA,
  claseEstadoPago,
  claseEstadoReserva
} from '../../../reservas/models/reserva-presentacion';
import { ReservaDetalleModal } from '../../components/reserva-detalle-modal';

const filasPorPagina = 10;
const paginaVacia: ReservasPaginaResponse = { content: [], page: 0, size: filasPorPagina, totalElements: 0, totalPages: 0 };
const estadoInicial = { cargando: true, error: '', datos: paginaVacia };
const ESTADOS_VALIDOS: EstadoReserva[] = ['PENDIENTE', 'OBSERVADA', 'CONFIRMADA', 'VENCIDA', 'CANCELADA'];

@Component({
  selector: 'vp-reservas-admin',
  imports: [CurrencyPipe, DatePipe, ReservaDetalleModal],
  templateUrl: './reservas.html',
  styleUrls: ['../gestion.css', './reservas.css']
})
export class ReservasAdmin {
  private readonly repo = inject(ReservasRepository);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly recarga = new BehaviorSubject<void>(undefined);

  readonly detalleModal = viewChild.required(ReservaDetalleModal);
  readonly estadosFiltro = ESTADOS_VALIDOS;
  readonly etiquetasReserva = ETIQUETAS_ESTADO_RESERVA;
  readonly etiquetasPago = ETIQUETAS_ESTADO_PAGO;
  readonly claseReserva = claseEstadoReserva;
  readonly clasePago = claseEstadoPago;

  readonly parametros = toSignal(this.route.queryParamMap, { initialValue: this.route.snapshot.queryParamMap });
  readonly estadoFiltro = computed(() => this.leerParametros(this.parametros()).estado);

  readonly fuente = toSignal(combineLatest([this.route.queryParamMap, this.recarga]).pipe(
    switchMap(([params]) => {
      const { estado, page } = this.leerParametros(params);
      return this.repo.listarReservasAdmin(estado, page, filasPorPagina).pipe(
        tap(datos => {
          if (datos.page > 0 && datos.page >= datos.totalPages) void this.irPagina(Math.max(0, datos.totalPages - 1), true);
        }),
        map(datos => ({ cargando: false, error: '', datos })),
        catchError(error => of({ cargando: false, error: mensajeErrorApi(error, 'No pudimos cargar las reservas.'), datos: paginaVacia })),
        startWith(estadoInicial)
      );
    })
  ), { initialValue: estadoInicial });

  readonly inicio = computed(() => this.fuente().datos.content.length ? this.fuente().datos.page * this.fuente().datos.size + 1 : 0);
  readonly fin = computed(() => this.inicio() ? this.inicio() + this.fuente().datos.content.length - 1 : 0);

  private leerParametros(params: ParamMap): { estado?: EstadoReserva; page: number } {
    const rawEstado = params.get('estado') as EstadoReserva | null;
    const estado = rawEstado && ESTADOS_VALIDOS.includes(rawEstado) ? rawEstado : undefined;
    const pagina = Number(params.get('pagina') ?? 1);
    const page = Number.isSafeInteger(pagina) && pagina >= 1 ? pagina - 1 : 0;
    return { estado, page };
  }

  filtrarEstado(estado: EstadoReserva | '') {
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { estado: estado || null, pagina: null },
      queryParamsHandling: 'merge'
    });
  }

  irPagina(page: number, replaceUrl = false) {
    return this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { pagina: page > 0 ? page + 1 : null },
      queryParamsHandling: 'merge',
      replaceUrl
    });
  }

  limpiar() { void this.router.navigate([], { relativeTo: this.route, queryParams: {} }); }
  recargar() { this.recarga.next(); }
}
