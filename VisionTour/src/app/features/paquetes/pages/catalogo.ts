import { Component, computed, inject } from '@angular/core';
import { ActivatedRoute, ParamMap, Router } from '@angular/router';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { BehaviorSubject, catchError, combineLatest, map, of, startWith, switchMap, tap } from 'rxjs';
import { PaquetesRepository } from '../data-access/paquetes.repository';
import { PaquetePublicoFiltroRequest, PaquetesPaginaResponse } from '../models/paquete-api';
import { DestinosRepository } from '../../destinos/data-access/destinos.repository';
import { PaqueteCard } from '../components/paquete-card';
import { mensajeErrorApi } from '../../../core/http/api-error';
import { BannerPagina } from '../../../shared/ui/banner-pagina';

const tamanoPagina = 9;
const paginaVacia: PaquetesPaginaResponse = { content: [], page: 0, size: tamanoPagina, totalElements: 0, totalPages: 0 };
const estadoInicial = { cargando: true, error: '', datos: paginaVacia };

@Component({ selector: 'vp-catalogo', imports: [BannerPagina, PaqueteCard, ReactiveFormsModule], templateUrl: './catalogo.html', styleUrl: './catalogo.css' })
export class Catalogo {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly repo = inject(PaquetesRepository);
  private readonly destinosRepo = inject(DestinosRepository);
  private readonly recarga = new BehaviorSubject<void>(undefined);
  readonly formFiltros = new FormGroup({
    destinoId: new FormControl('', { nonNullable: true }),
    precioMin: new FormControl<number | null>(null, Validators.min(0)),
    precioMax: new FormControl<number | null>(null, Validators.min(0))
  });

  readonly parametros = toSignal(this.route.queryParamMap, { initialValue: this.route.snapshot.queryParamMap });
  // Carga los destinos activos públicos desde /api/public/destinos.
  readonly destinos = toSignal(this.destinosRepo.listarPublicos().pipe(catchError(() => of([]))), { initialValue: [] });
  readonly filtros = computed<PaquetePublicoFiltroRequest>(() => this.leerFiltros(this.parametros()));
  readonly contexto = computed(() => {
    const f = this.filtros();
    return {
      buscar: f.buscar,
      destinoId: f.destinoId,
      precioMin: f.precioMin,
      precioMax: f.precioMax
    };
  });

  readonly estado = toSignal(combineLatest([this.route.queryParamMap, this.recarga]).pipe(
    tap(([params]) => {
      const filtros = this.leerFiltros(params);
      this.formFiltros.reset({ destinoId: filtros.destinoId ? String(filtros.destinoId) : '', precioMin: filtros.precioMin ?? null, precioMax: filtros.precioMax ?? null });
    }),
    switchMap(([params]) => this.repo.listarPublicos(this.leerFiltros(params)).pipe(
      tap(datos => {
        if (datos.page > 0 && datos.page >= datos.totalPages) void this.irPagina(Math.max(0, datos.totalPages - 1), true);
      }),
      map(datos => ({ cargando: false, error: '', datos })),
      catchError(error => of({ cargando: false, error: mensajeErrorApi(error, 'No pudimos cargar las experiencias.'), datos: paginaVacia })),
      startWith(estadoInicial)
    ))
  ), { initialValue: estadoInicial });

  readonly resultados = computed(() => this.estado().datos.content);
  readonly inicio = computed(() => this.estado().datos.content.length ? this.estado().datos.page * this.estado().datos.size + 1 : 0);
  readonly fin = computed(() => this.inicio() ? this.inicio() + this.estado().datos.content.length - 1 : 0);

  private leerFiltros(p: ParamMap): PaquetePublicoFiltroRequest {
    const pagina = Number(p.get('pagina') ?? 1);
    const destino = Number(p.get('destinoId'));
    const minRaw = p.get('precioMin');
    const maxRaw = p.get('precioMax');
    const precioMin = minRaw !== null && minRaw !== '' && Number.isFinite(Number(minRaw)) && Number(minRaw) >= 0 ? Number(minRaw) : undefined;
    const precioMax = maxRaw !== null && maxRaw !== '' && Number.isFinite(Number(maxRaw)) && Number(maxRaw) >= 0 ? Number(maxRaw) : undefined;
    return {
      buscar: p.get('buscar')?.trim().slice(0, 150) || undefined,
      destinoId: Number.isSafeInteger(destino) && destino > 0 ? destino : undefined,
      precioMin,
      precioMax: precioMin !== undefined && precioMax !== undefined && precioMax < precioMin ? precioMin : precioMax,
      page: Number.isSafeInteger(pagina) && pagina >= 1 ? pagina - 1 : 0,
      size: tamanoPagina
    };
  }

  aplicarFiltros() {
    if (this.formFiltros.invalid) return;
    const filtros = this.formFiltros.getRawValue();
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { destinoId: filtros.destinoId || null, precioMin: filtros.precioMin, precioMax: filtros.precioMax, pagina: null },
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

  limpiar() {
    this.formFiltros.reset();
    void this.router.navigate(['/paquetes']);
  }
  reintentar() { this.recarga.next(); }
}
