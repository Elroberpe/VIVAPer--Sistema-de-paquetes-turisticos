import { Component, computed, inject, signal } from '@angular/core';
import { CurrencyPipe, DatePipe, DecimalPipe } from '@angular/common';
import { ActivatedRoute, Router } from '@angular/router';
import { toSignal } from '@angular/core/rxjs-interop';
import { Subject, catchError, combineLatest, firstValueFrom, map, merge, of, startWith, switchMap } from 'rxjs';
import { mensajeErrorApi } from '../../../../core/http/api-error';
import {
  ETIQUETAS_CUENTA_RECEPTORA,
  ETIQUETAS_ESTADO_DEVOLUCION,
  ETIQUETAS_ESTADO_PAGO,
  ETIQUETAS_ESTADO_RESERVA,
  ETIQUETAS_METODO_PAGO
} from '../../../reservas/models/reserva-presentacion';
import { EstadoDevolucion, EstadoPago, EstadoReserva } from '../../../reservas/models/reserva';
import { EstadoPaquete } from '../../../paquetes/models/paquete-api';
import { ReportesRepository } from '../../data-access/reportes.repository';
import {
  FormatoReporte,
  ReporteDestinosResponse,
  ReporteDevolucionesResponse,
  ReporteIngresosResponse,
  ReportePagosResponse,
  ReportePaquetesResponse,
  ReporteReservasResponse,
  TipoReporte
} from '../../models/reporte-api';

type ReporteResultado =
  | { tipo: 'INGRESOS'; data: ReporteIngresosResponse }
  | { tipo: 'DEVOLUCIONES'; data: ReporteDevolucionesResponse }
  | { tipo: 'RESERVAS'; data: ReporteReservasResponse }
  | { tipo: 'PAGOS'; data: ReportePagosResponse }
  | { tipo: 'PAQUETES'; data: ReportePaquetesResponse }
  | { tipo: 'DESTINOS'; data: ReporteDestinosResponse };

interface EstadoCargaReporte {
  cargando: boolean;
  error: string;
  resultado: ReporteResultado | null;
}

/** Devuelve mes y año actual en zona horaria America/Lima. */
export function periodoActualLima(referencia = new Date()): { anio: number; mes: number } {
  const iso = new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Lima' }).format(referencia);
  const [anio, mes] = iso.split('-').map(Number);
  return { anio, mes };
}

@Component({
  selector: 'vp-reportes-admin',
  imports: [CurrencyPipe, DatePipe, DecimalPipe],
  templateUrl: './reportes.html',
  styleUrls: ['../gestion.css', './reportes.css']
})
export class ReportesAdmin {
  private readonly repo = inject(ReportesRepository);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly recarga = new Subject<void>();

  readonly etiquetasReserva = ETIQUETAS_ESTADO_RESERVA;
  readonly etiquetasPago = ETIQUETAS_ESTADO_PAGO;
  readonly etiquetasDevolucion = ETIQUETAS_ESTADO_DEVOLUCION;
  readonly etiquetasMetodo = ETIQUETAS_METODO_PAGO;
  readonly etiquetasCuenta = ETIQUETAS_CUENTA_RECEPTORA;

  readonly tabs: { id: TipoReporte; etiqueta: string; icono: string }[] = [
    { id: 'INGRESOS', etiqueta: 'Ingresos', icono: 'bi-cash-stack' },
    { id: 'DEVOLUCIONES', etiqueta: 'Devoluciones', icono: 'bi-arrow-return-left' },
    { id: 'RESERVAS', etiqueta: 'Reservas', icono: 'bi-calendar-check' },
    { id: 'PAGOS', etiqueta: 'Pagos', icono: 'bi-credit-card' },
    { id: 'PAQUETES', etiqueta: 'Paquetes', icono: 'bi-suitcase-lg' },
    { id: 'DESTINOS', etiqueta: 'Destinos', icono: 'bi-geo-alt' }
  ];

  readonly meses = [
    { valor: 1, etiqueta: 'Enero' },
    { valor: 2, etiqueta: 'Febrero' },
    { valor: 3, etiqueta: 'Marzo' },
    { valor: 4, etiqueta: 'Abril' },
    { valor: 5, etiqueta: 'Mayo' },
    { valor: 6, etiqueta: 'Junio' },
    { valor: 7, etiqueta: 'Julio' },
    { valor: 8, etiqueta: 'Agosto' },
    { valor: 9, etiqueta: 'Septiembre' },
    { valor: 10, etiqueta: 'Octubre' },
    { valor: 11, etiqueta: 'Noviembre' },
    { valor: 12, etiqueta: 'Diciembre' }
  ];

  private readonly actual = periodoActualLima();
  readonly anios = Array.from({ length: Math.max(8, this.actual.anio - 2023 + 3) }, (_, i) => this.actual.anio + 1 - i);

  readonly exportando = signal<FormatoReporte | null>(null);
  readonly errorExportacion = signal('');

  // Sincroniza tipo, año y mes con los query params de la URL para preservar la consulta al recargar.
  private readonly filtros$ = this.route.queryParamMap.pipe(
    map(params => {
      const rawTipo = (params.get('tipo') ?? '').toUpperCase();
      const tipo: TipoReporte = this.tabs.some(t => t.id === rawTipo) ? (rawTipo as TipoReporte) : 'INGRESOS';
      const rawAnio = Number(params.get('anio'));
      const rawMes = Number(params.get('mes'));
      const anio = Number.isInteger(rawAnio) && rawAnio >= 2020 && rawAnio <= 2100 ? rawAnio : this.actual.anio;
      const mes = Number.isInteger(rawMes) && rawMes >= 1 && rawMes <= 12 ? rawMes : this.actual.mes;
      return { tipo, anio, mes };
    })
  );

  readonly filtros = toSignal(this.filtros$, { initialValue: { tipo: 'INGRESOS' as TipoReporte, ...this.actual } });

  readonly etiquetaPeriodo = computed(() => {
    const { mes, anio } = this.filtros();
    const nombreMes = this.meses.find(m => m.valor === mes)?.etiqueta ?? String(mes);
    return `${nombreMes} ${anio}`;
  });

  // Cancela automáticamente consultas previas si el admin cambia rápido de pestaña o periodo.
  readonly fuente = toSignal(
    combineLatest([this.filtros$, this.recarga.pipe(startWith(undefined))]).pipe(
      switchMap(([{ tipo, anio, mes }]) =>
        merge(
          of<EstadoCargaReporte>({ cargando: true, error: '', resultado: null }),
          this.consultarReporte(tipo, anio, mes).pipe(
            map((resultado): EstadoCargaReporte => ({ cargando: false, error: '', resultado })),
            catchError(err => of<EstadoCargaReporte>({
              cargando: false,
              error: mensajeErrorApi(err, 'No pudimos cargar el reporte del periodo seleccionado.'),
              resultado: null
            }))
          )
        )
      )
    ),
    { initialValue: { cargando: true, error: '', resultado: null } as EstadoCargaReporte }
  );

  readonly cantidadFilas = computed(() => {
    const res = this.fuente().resultado;
    return res ? res.data.filas.length : 0;
  });

  seleccionarTipo(tipo: TipoReporte) {
    if (this.filtros().tipo === tipo) return;
    this.errorExportacion.set('');
    this.actualizarQuery({ tipo });
  }

  cambiarMes(mes: string) {
    const valor = Number(mes);
    if (!Number.isInteger(valor) || valor < 1 || valor > 12) return;
    this.errorExportacion.set('');
    this.actualizarQuery({ mes: valor });
  }

  cambiarAnio(anio: string) {
    const valor = Number(anio);
    if (!Number.isInteger(valor) || valor < 2020 || valor > 2100) return;
    this.errorExportacion.set('');
    this.actualizarQuery({ anio: valor });
  }

  recargar() {
    this.errorExportacion.set('');
    this.recarga.next();
  }

  async exportar(formato: FormatoReporte) {
    if (this.exportando() !== null) return;
    const { tipo, anio, mes } = this.filtros();
    this.exportando.set(formato);
    this.errorExportacion.set('');

    let urlObjeto: string | null = null;
    try {
      const archivo = await firstValueFrom(this.repo.exportar(tipo, anio, mes, formato));
      urlObjeto = URL.createObjectURL(archivo.blob);
      const enlace = document.createElement('a');
      enlace.href = urlObjeto;
      enlace.download = archivo.nombreArchivo;
      enlace.click();
    } catch (error) {
      this.errorExportacion.set(mensajeErrorApi(error, `No pudimos exportar el reporte en formato ${formato}.`));
    } finally {
      if (urlObjeto) URL.revokeObjectURL(urlObjeto);
      this.exportando.set(null);
    }
  }

  claseReserva(estado: EstadoReserva) {
    const mapa: Record<EstadoReserva, string> = {
      PENDIENTE: 'badge-pending',
      OBSERVADA: 'badge-warning',
      CONFIRMADA: 'badge-success',
      VENCIDA: 'badge-neutral',
      CANCELADA: 'badge-danger'
    };
    return mapa[estado];
  }

  clasePago(estado: EstadoPago | null) {
    if (!estado) return 'badge-neutral';
    const mapa: Record<EstadoPago, string> = {
      EN_REVISION: 'badge-pending',
      RECHAZADO: 'badge-danger',
      APROBADO: 'badge-success',
      DEVUELTO: 'badge-neutral'
    };
    return mapa[estado];
  }

  claseDevolucion(estado: EstadoDevolucion) {
    return estado === 'COMPLETADA' ? 'badge-success' : 'badge-warning';
  }

  clasePaquete(estado: EstadoPaquete) {
    return estado === 'PUBLICADO' ? 'badge-success' : 'badge-neutral';
  }

  private consultarReporte(tipo: TipoReporte, anio: number, mes: number) {
    switch (tipo) {
      case 'INGRESOS':
        return this.repo.obtenerIngresos(anio, mes).pipe(map((data): ReporteResultado => ({ tipo: 'INGRESOS', data })));
      case 'DEVOLUCIONES':
        return this.repo.obtenerDevoluciones(anio, mes).pipe(map((data): ReporteResultado => ({ tipo: 'DEVOLUCIONES', data })));
      case 'RESERVAS':
        return this.repo.obtenerReservas(anio, mes).pipe(map((data): ReporteResultado => ({ tipo: 'RESERVAS', data })));
      case 'PAGOS':
        return this.repo.obtenerPagos(anio, mes).pipe(map((data): ReporteResultado => ({ tipo: 'PAGOS', data })));
      case 'PAQUETES':
        return this.repo.obtenerPaquetes(anio, mes).pipe(map((data): ReporteResultado => ({ tipo: 'PAQUETES', data })));
      case 'DESTINOS':
        return this.repo.obtenerDestinos(anio, mes).pipe(map((data): ReporteResultado => ({ tipo: 'DESTINOS', data })));
    }
  }

  private actualizarQuery(parcial: Partial<{ tipo: TipoReporte; anio: number; mes: number }>) {
    const actual = this.filtros();
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { ...actual, ...parcial },
      queryParamsHandling: 'merge'
    });
  }
}
