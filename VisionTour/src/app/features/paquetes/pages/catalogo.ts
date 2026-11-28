import { Component, computed, inject } from '@angular/core';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, ParamMap, Router, RouterLink } from '@angular/router';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { BehaviorSubject, catchError, combineLatest, debounceTime, distinctUntilChanged, map, of, startWith, switchMap, tap } from 'rxjs';
import { PaquetesRepository } from '../data-access/paquetes.repository';
import { PaquetePublicoFiltroRequest, PaquetesPaginaResponse } from '../models/paquete-api';
import { DestinosRepository } from '../../destinos/data-access/destinos.repository';
import { PaqueteCard } from '../components/paquete-card';
import { Buscador } from '../components/buscador';
import { FavoritosService } from '../../../core/services/favoritos.service';
import { mensajeErrorApi } from '../../../core/http/api-error';

const tamanoPagina = 9;
const paginaVacia: PaquetesPaginaResponse = { content: [], page: 0, size: tamanoPagina, totalElements: 0, totalPages: 0 };
const estadoInicial = { cargando: true, error: '', datos: paginaVacia };

@Component({ selector: 'vp-catalogo', imports: [ReactiveFormsModule, RouterLink, Buscador, PaqueteCard], templateUrl: './catalogo.html', styleUrl: './catalogo.css' })
export class Catalogo {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly repo = inject(PaquetesRepository);
  private readonly destinosRepo = inject(DestinosRepository);
  private readonly favoritos = inject(FavoritosService);
  private readonly recarga = new BehaviorSubject<void>(undefined);

  readonly buscarControl = new FormControl('', { nonNullable: true });
  readonly parametros = toSignal(this.route.queryParamMap, { initialValue: this.route.snapshot.queryParamMap });
  // Carga los destinos activos públicos desde /api/public/destinos.
  readonly destinos = toSignal(this.destinosRepo.listarPublicos().pipe(catchError(() => of([]))), { initialValue: [] });
  readonly filtros = computed<PaquetePublicoFiltroRequest>(() => this.leerFiltros(this.parametros()));
  readonly soloFavoritos = computed(() => this.parametros().get('favoritos') === '1');
  readonly contexto = computed(() => {
    const f = this.filtros();
    return {
      buscar: f.buscar,
      destinoId: f.destinoId,
      precioMin: f.precioMin,
      precioMax: f.precioMax,
      favoritos: this.soloFavoritos() ? '1' : undefined
    };
  });

  readonly estado = toSignal(combineLatest([this.route.queryParamMap, this.recarga]).pipe(
    switchMap(([params]) => this.repo.listarPublicos(this.leerFiltros(params)).pipe(
      tap(datos => {
        if (datos.page > 0 && datos.page >= datos.totalPages) void this.irPagina(Math.max(0, datos.totalPages - 1), true);
      }),
      map(datos => ({ cargando: false, error: '', datos })),
      catchError(error => of({ cargando: false, error: mensajeErrorApi(error, 'No pudimos cargar las experiencias.'), datos: paginaVacia })),
      startWith(estadoInicial)
    ))
  ), { initialValue: estadoInicial });

  readonly resultados = computed(() => this.estado().datos.content.filter(p => !this.soloFavoritos() || this.favoritos.ids().includes(String(p.id))));
  readonly inicio = computed(() => this.estado().datos.content.length ? this.estado().datos.page * this.estado().datos.size + 1 : 0);
  readonly fin = computed(() => this.inicio() ? this.inicio() + this.estado().datos.content.length - 1 : 0);

  constructor() {
    this.route.queryParamMap.pipe(takeUntilDestroyed()).subscribe(params => {
      this.buscarControl.setValue(params.get('buscar')?.slice(0, 150) ?? '', { emitEvent: false });
    });
    this.buscarControl.valueChanges.pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed()).subscribe(valor => {
      const buscar = valor.trim().slice(0, 150);
      if (buscar !== (this.leerFiltros(this.route.snapshot.queryParamMap).buscar ?? '')) {
        this.actualizar('buscar', buscar);
      }
    });
  }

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

  actualizar(clave: string, valor: string) {
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { [clave]: valor || null, pagina: null },
      queryParamsHandling: 'merge',
      replaceUrl: clave === 'buscar'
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

  limpiar() { void this.router.navigate(['/paquetes']); }
  reintentar() { this.recarga.next(); }
}
