import { Component, computed, inject, signal, viewChild } from '@angular/core';
import { CurrencyPipe } from '@angular/common';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, CanDeactivateFn, ParamMap, Router } from '@angular/router';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { BehaviorSubject, catchError, combineLatest, debounceTime, distinctUntilChanged, firstValueFrom, map, of, startWith, switchMap, tap } from 'rxjs';
import { AuthSessionService } from '../../../../core/auth/auth-session.service';
import { AlertasService } from '../../../../core/services/alertas.service';
import { mensajeErrorApi } from '../../../../core/http/api-error';
import { DestinosRepository } from '../../../destinos/data-access/destinos.repository';
import { PaquetesRepository } from '../../../paquetes/data-access/paquetes.repository';
import { EstadoPaquete, PaqueteFiltroRequest, PaquetesPaginaResponse, PaqueteResumenResponse } from '../../../paquetes/models/paquete-api';
import { PaqueteCrearModal } from '../../components/paquete-crear-modal';
import { PaqueteDetalleModal } from '../../components/paquete-detalle-modal';

const filasPorPagina = 10;
const paginaVacia: PaquetesPaginaResponse = { content: [], page: 0, size: filasPorPagina, totalElements: 0, totalPages: 0 };
const estadoInicial = { cargando: true, error: '', datos: paginaVacia };

@Component({
  selector: 'vp-paquetes-admin',
  imports: [CurrencyPipe, ReactiveFormsModule, PaqueteCrearModal, PaqueteDetalleModal],
  templateUrl: './paquetes.html',
  styleUrls: ['../gestion.css', './paquetes.css']
})
export class PaquetesAdmin {
  private readonly repo = inject(PaquetesRepository);
  private readonly destinosRepo = inject(DestinosRepository);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly auth = inject(AuthSessionService);
  private readonly alertas = inject(AlertasService);
  private readonly recarga = new BehaviorSubject<void>(undefined);

  readonly crearModal = viewChild.required(PaqueteCrearModal);
  readonly detalleModal = viewChild.required(PaqueteDetalleModal);

  readonly busqueda = new FormControl('', { nonNullable: true });
  readonly parametros = toSignal(this.route.queryParamMap, { initialValue: this.route.snapshot.queryParamMap });
  readonly destinos = toSignal(this.destinosRepo.listar().pipe(catchError(() => of([]))), { initialValue: [] });
  readonly estadoFiltro = computed(() => this.filtros(this.parametros()).estado);
  readonly destinoFiltro = computed(() => this.filtros(this.parametros()).destinoId);

  readonly cambiando = signal<number | null>(null);
  readonly mensaje = signal('');
  readonly errorAccion = signal('');

  readonly fuente = toSignal(combineLatest([this.route.queryParamMap, this.recarga]).pipe(
    switchMap(([params]) => this.repo.listarAdmin(this.filtros(params)).pipe(
      tap(datos => {
        if (datos.page > 0 && datos.page >= datos.totalPages) void this.irPagina(Math.max(0, datos.totalPages - 1), true);
      }),
      map(datos => ({ cargando: false, error: '', datos })),
      catchError(error => of({ cargando: false, error: mensajeErrorApi(error, 'No pudimos cargar los paquetes.'), datos: paginaVacia })),
      startWith(estadoInicial)
    ))
  ), { initialValue: estadoInicial });

  readonly inicio = computed(() => this.fuente().datos.content.length ? this.fuente().datos.page * this.fuente().datos.size + 1 : 0);
  readonly fin = computed(() => this.inicio() ? this.inicio() + this.fuente().datos.content.length - 1 : 0);

  constructor() {
    this.route.queryParamMap.pipe(takeUntilDestroyed()).subscribe(params => {
      this.busqueda.setValue(params.get('q')?.slice(0, 150) ?? '', { emitEvent: false });
    });
    this.busqueda.valueChanges.pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed()).subscribe(valor => {
      const buscar = valor.trim().slice(0, 150);
      if (buscar !== (this.filtros(this.route.snapshot.queryParamMap).buscar ?? '')) this.filtrar('q', buscar);
    });
  }

  private filtros(params: ParamMap): PaqueteFiltroRequest {
    const pagina = Number(params.get('pagina') ?? 1);
    const destino = Number(params.get('destinoId'));
    const estadoRaw = params.get('estado');
    const estado: EstadoPaquete | undefined =
      estadoRaw === 'PUBLICADO' || estadoRaw === 'INACTIVO' || estadoRaw === 'BORRADOR' ? estadoRaw : undefined;
    return {
      page: Number.isSafeInteger(pagina) && pagina >= 1 ? pagina - 1 : 0,
      size: filasPorPagina,
      buscar: params.get('q')?.trim().slice(0, 150) || undefined,
      destinoId: Number.isSafeInteger(destino) && destino > 0 ? destino : undefined,
      estado
    };
  }

  filtrar(clave: 'q' | 'estado' | 'destinoId', valor: string) {
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { [clave]: valor || null, pagina: null },
      queryParamsHandling: 'merge',
      replaceUrl: clave === 'q'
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

  paqueteGuardado(paquete: PaqueteResumenResponse, edicion = false) {
    this.mensaje.set(`Paquete "${paquete.nombre}" ${edicion ? 'actualizado' : 'publicado'} correctamente.`);
    this.errorAccion.set('');
    this.recargar();
  }

  // Alterna el estado comercial del paquete entre PUBLICADO e INACTIVO con confirmación previa.
  async cambiarEstado(paquete: PaqueteResumenResponse) {
    if ((paquete.estado !== 'PUBLICADO' && paquete.estado !== 'INACTIVO') || this.cambiando() !== null || !this.auth.esAdministrador()) return;
    const activar = paquete.estado === 'INACTIVO';
    const estadoObjetivo: EstadoPaquete = activar ? 'PUBLICADO' : 'INACTIVO';
    const accion = activar ? 'Activar' : 'Desactivar';
    const detalleConfirmacion = activar
      ? 'Volverá a mostrarse en el catálogo público y admitirá nuevas reservas según sus salidas vigentes.'
      : 'Se ocultará del catálogo público y no admitirá nuevas reservas, sin afectar las reservas previas.';

    this.cambiando.set(paquete.id);
    this.mensaje.set('');
    this.errorAccion.set('');
    try {
      const confirmar = await this.alertas.confirmar(`¿${accion} el paquete "${paquete.nombre}"?`, detalleConfirmacion, accion);
      if (!confirmar) return;
      await firstValueFrom(this.repo.cambiarEstado(paquete.id, estadoObjetivo));
      this.mensaje.set(`Paquete "${paquete.nombre}" ${activar ? 'activado' : 'desactivado'} correctamente.`);
      this.recargar();
    } catch (error) {
      this.errorAccion.set(mensajeErrorApi(error, `No pudimos ${accion.toLowerCase()} el paquete.`));
    } finally {
      this.cambiando.set(null);
    }
  }

  async confirmarSalida(): Promise<boolean> {
    if (this.cambiando() !== null) return false;
    return (await this.crearModal().confirmarSalida()) && (await this.detalleModal().confirmarSalida());
  }
}

export const cambiosPaquetesGuard: CanDeactivateFn<PaquetesAdmin> = componente => componente.confirmarSalida();
