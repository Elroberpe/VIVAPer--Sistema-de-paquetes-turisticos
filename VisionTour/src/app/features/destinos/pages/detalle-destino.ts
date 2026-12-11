import { Component, computed, inject } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { BehaviorSubject, catchError, combineLatest, distinctUntilChanged, map, of, startWith, switchMap } from 'rxjs';
import { DestinosRepository } from '../data-access/destinos.repository';
import { mensajeDestinosPublicos } from '../data-access/destinos-errors';
import { Destino } from '../models/destino';
import { DestinoImagen } from '../components/destino-imagen';
import { PaquetesRepository } from '../../paquetes/data-access/paquetes.repository';
import { PaquetesPaginaResponse } from '../../paquetes/models/paquete-api';
import { PaqueteCard } from '../../paquetes/components/paquete-card';
import { mensajeErrorApi } from '../../../core/http/api-error';

const tamanoPaginaPaquetes = 6;
const paginaPaquetesVacia: PaquetesPaginaResponse = {
  content: [],
  page: 0,
  size: tamanoPaginaPaquetes,
  totalElements: 0,
  totalPages: 0
};
const estadoInicial = { cargando: true, error: '', noDisponible: false, destino: null as Destino | null };
const estadoPaquetesInicial = { cargando: true, error: '', datos: paginaPaquetesVacia };

@Component({
  selector: 'vp-detalle-destino',
  imports: [RouterLink, DestinoImagen, PaqueteCard],
  templateUrl: './detalle-destino.html',
  styleUrl: './detalle-destino.css'
})
export class DetalleDestino {
  private readonly repo = inject(DestinosRepository);
  private readonly paquetesRepo = inject(PaquetesRepository);
  private readonly route = inject(ActivatedRoute);
  private readonly recarga = new BehaviorSubject<void>(undefined);
  private readonly paginaPaquetes = new BehaviorSubject<number>(0);
  private readonly recargaPaquetes = new BehaviorSubject<void>(undefined);

  readonly estado = toSignal(combineLatest([this.route.paramMap, this.recarga]).pipe(switchMap(([params]) => {
    const parametro = params.get('idDestino') ?? '';
    const id = Number(parametro);
    if (!/^\d+$/.test(parametro) || !Number.isSafeInteger(id) || id <= 0) {
      return of({ ...estadoInicial, cargando: false, noDisponible: true });
    }
    return this.repo.detallePublico(id).pipe(
      map(destino => ({ cargando: false, error: '', noDisponible: false, destino })),
      catchError(error => {
        const noDisponible = error instanceof HttpErrorResponse && error.status === 404;
        return of({ cargando: false, error: noDisponible ? '' : mensajeDestinosPublicos(error), noDisponible, destino: null });
      }),
      startWith(estadoInicial)
    );
  })), { initialValue: estadoInicial });

  // Solo consulta paquetes publicados cuando existe un destino activo cargado (CA-CD02-02 / CA-CD02-04).
  private readonly destinoActivoId = computed(() => this.estado().destino?.idDestino ?? null);

  readonly estadoPaquetes = toSignal(
    toObservable(this.destinoActivoId).pipe(
      distinctUntilChanged(),
      switchMap(destinoId => {
        if (!destinoId) {
          return of({ cargando: false, error: '', datos: paginaPaquetesVacia });
        }
        // Reinicia a la primera página cuando el visitante navega a otro destino.
        this.paginaPaquetes.next(0);
        return combineLatest([this.paginaPaquetes, this.recargaPaquetes]).pipe(
          switchMap(([page]) =>
            this.paquetesRepo.listarPublicos({ destinoId, page, size: tamanoPaginaPaquetes }).pipe(
              map(datos => ({ cargando: false, error: '', datos })),
              catchError(error => of({
                cargando: false,
                error: mensajeErrorApi(error, 'No pudimos cargar los paquetes publicados de este destino.'),
                datos: paginaPaquetesVacia
              })),
              startWith(estadoPaquetesInicial)
            )
          )
        );
      })
    ),
    { initialValue: { cargando: false, error: '', datos: paginaPaquetesVacia } }
  );

  readonly paquetes = computed(() => this.estadoPaquetes().datos.content);
  readonly inicioPaquetes = computed(() => this.paquetes().length ? this.estadoPaquetes().datos.page * this.estadoPaquetes().datos.size + 1 : 0);
  readonly finPaquetes = computed(() => this.inicioPaquetes() ? this.inicioPaquetes() + this.paquetes().length - 1 : 0);

  reintentar() { this.recarga.next(); }

  reintentarPaquetes() { this.recargaPaquetes.next(); }

  irPaginaPaquetes(page: number) {
    const totalPages = this.estadoPaquetes().datos.totalPages;
    if (page < 0 || page >= totalPages) return;
    this.paginaPaquetes.next(page);
  }
}
