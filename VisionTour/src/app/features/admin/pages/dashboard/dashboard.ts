import { Component, Signal, computed, inject } from '@angular/core';
import { CurrencyPipe, DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { BehaviorSubject, Observable, catchError, combineLatest, map, of, startWith, switchMap } from 'rxjs';
import { DashboardRepository } from '../../data-access/dashboard.repository';
import { DASHBOARD_AHORA, EstadoDashboard, MESES_DASHBOARD, periodoEnPeru } from '../../models/dashboard';
import { DashboardEstado } from '../../components/dashboard-estado';
import { DashboardGrafico } from '../../components/dashboard-grafico';
import { DashboardRanking } from '../../components/dashboard-ranking';
import {
  ETIQUETAS_ESTADO_PAGO,
  ETIQUETAS_ESTADO_RESERVA,
  claseEstadoPago,
  claseEstadoReserva
} from '../../../reservas/models/reserva-presentacion';

@Component({
  selector: 'vp-dashboard-admin',
  imports: [CurrencyPipe, DatePipe, DecimalPipe, FormsModule, RouterLink, DashboardEstado, DashboardGrafico, DashboardRanking],
  templateUrl: './dashboard.html',
  styleUrls: ['../gestion.css', '../../../reservas/components/estados-reserva.css', './dashboard.css']
})
export class DashboardAdmin {
  private readonly repo = inject(DashboardRepository);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  readonly hoy = periodoEnPeru(inject(DASHBOARD_AHORA));
  readonly meses = MESES_DASHBOARD;
  // Rango de años seleccionables alineado con el contrato del backend (desde 2020 hasta el año actual).
  readonly anios = Array.from({ length: Math.max(1, this.hoy.anio - 2019) }, (_, index) => this.hoy.anio - index);
  // Helpers de etiquetas y estilos de estado reutilizados del módulo de reservas.
  readonly etiquetasReserva = ETIQUETAS_ESTADO_RESERVA;
  readonly etiquetasPago = ETIQUETAS_ESTADO_PAGO;
  readonly claseReserva = claseEstadoReserva;
  readonly clasePago = claseEstadoPago;
  private readonly parametros = toSignal(this.route.queryParamMap, { initialValue: this.route.snapshot.queryParamMap });

  // Recargas independientes para reintentar cada indicador sin afectar a los demás.
  private readonly recargas = {
    ingresos: new BehaviorSubject(0),
    egresos: new BehaviorSubject(0),
    ingresosAnuales: new BehaviorSubject(0),
    reservasAnuales: new BehaviorSubject(0),
    paquetes: new BehaviorSubject(0),
    destinos: new BehaviorSubject(0),
    pendientes: new BehaviorSubject(0)
  };

  readonly periodo = computed(
    () => ({ anio: this.leerAnio('anio'), mes: this.leerMes() }),
    { equal: (a, b) => a.anio === b.anio && a.mes === b.mes }
  );
  // Filtros anuales independientes para cada gráfico mensual.
  readonly anioIngresos = computed(() => this.leerAnio('anioIngresos'));
  readonly anioReservas = computed(() => this.leerAnio('anioReservas'));
  readonly etiquetaPeriodo = computed(() => `${this.meses[this.periodo().mes - 1]} ${this.periodo().anio}`);
  readonly periodoParcial = computed(() => this.periodo().anio === this.hoy.anio && this.periodo().mes === this.hoy.mes);
  readonly periodoFuturo = computed(() => this.periodo().anio === this.hoy.anio && this.periodo().mes > this.hoy.mes);

  // Cada indicador consulta su endpoint por separado con switchMap para descartar respuestas obsoletas.
  readonly ingresos = this.consultar(this.periodo, periodo => this.repo.ingresos(periodo), 'ingresos');
  readonly egresos = this.consultar(this.periodo, periodo => this.repo.egresos(periodo), 'egresos');
  readonly ingresosAnuales = this.consultar(this.anioIngresos, anio => this.repo.ingresosPorMes(anio), 'ingresosAnuales');
  readonly reservasAnuales = this.consultar(this.anioReservas, anio => this.repo.reservasPorMes(anio), 'reservasAnuales');
  readonly paquetes = this.consultar(this.periodo, periodo => this.repo.paquetes(periodo), 'paquetes');
  readonly destinos = this.consultar(this.periodo, periodo => this.repo.destinos(periodo), 'destinos');
  // Las reservas pendientes son globales y no dependen del filtro mensual ni anual.
  readonly pendientes = this.consultar(computed(() => true), () => this.repo.pendientes(), 'pendientes');
  readonly valoresIngresos = computed(() => this.ingresosAnuales().datos?.meses.map(m => m.total) ?? []);
  readonly valoresReservas = computed(() => this.reservasAnuales().datos?.meses.map(m => m.cantidadReservas) ?? []);

  cambiarFiltro(clave: 'mes' | 'anio' | 'anioIngresos' | 'anioReservas', valor: string | number) {
    const numero = Number(valor);
    if (!Number.isInteger(numero) || (clave === 'mes' ? numero < 1 || numero > 12 : !this.anios.includes(numero))) return;
    void this.router.navigate([], { relativeTo: this.route, queryParams: { [clave]: numero }, queryParamsHandling: 'merge' });
  }

  reintentar(indicador: keyof typeof this.recargas) {
    const recarga = this.recargas[indicador];
    recarga.next(recarga.value + 1);
  }

  private leerAnio(clave: 'anio' | 'anioIngresos' | 'anioReservas') {
    const valor = Number(this.parametros().get(clave));
    return this.anios.includes(valor) ? valor : this.hoy.anio;
  }

  private leerMes() {
    const valor = Number(this.parametros().get('mes'));
    return Number.isInteger(valor) && valor >= 1 && valor <= 12 ? valor : this.hoy.mes;
  }

  private consultar<P, T>(
    parametros: Signal<P>,
    buscar: (parametros: P) => Observable<T>,
    indicador: keyof typeof this.recargas
  ): Signal<EstadoDashboard<T>> {
    const inicial: EstadoDashboard<T> = { cargando: true, error: '', datos: null };
    return toSignal(
      combineLatest([toObservable(parametros), this.recargas[indicador]]).pipe(
        switchMap(([valor]) => buscar(valor).pipe(
          map(datos => ({ cargando: false, error: '', datos } satisfies EstadoDashboard<T>)),
          catchError(() => of({ cargando: false, error: 'No pudimos cargar este indicador. Vuelve a intentarlo.', datos: null } satisfies EstadoDashboard<T>)),
          startWith(inicial)
        ))
      ),
      { initialValue: inicial }
    );
  }
}
