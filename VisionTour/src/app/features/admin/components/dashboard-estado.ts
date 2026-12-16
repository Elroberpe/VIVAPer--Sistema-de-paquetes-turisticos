import { Component, input, output } from '@angular/core';

// Muestra estados de carga, error con reintento, vacío o "no disponible" para cada panel del dashboard.
@Component({
  selector: 'vp-dashboard-estado',
  host: { '[class.inverse]': 'inverso()' },
  template: `
    @if (cargando()) {
      <div class="panel-state loading" role="status"><span class="spinner-border spinner-border-sm" aria-hidden="true"></span><span>Cargando datos…</span></div>
    } @else if (error()) {
      <div class="panel-state error" role="alert"><i class="bi bi-exclamation-circle" aria-hidden="true"></i><p>{{ error() }}</p><button class="btn btn-outline-brand btn-sm" type="button" (click)="reintentar.emit()">Reintentar</button></div>
    } @else {
      <div class="panel-state"><i class="bi" [class]="'bi ' + icono()" aria-hidden="true"></i><p>{{ vacio() }}</p>@if (sugerencia()) { <small>{{ sugerencia() }}</small> }</div>
    }
  `,
  styles: `
    :host { display: block; } .panel-state { min-height: 140px; display: flex; flex-direction: column; justify-content: center; align-items: center; gap: 9px; text-align: center; padding: 20px; color: var(--color-text-muted); font-size: 12px; }
    .panel-state > i { font-size: 25px; opacity: .7; } p { margin: 0; max-width: 300px; line-height: 1.7; } small { font-size: 11px; } .loading { min-height: 100px; flex-direction: row; } .error { color: var(--color-error); } .error .btn { margin-top: 4px; }
    :host(.inverse) .panel-state { color: var(--vp-primary-fixed-dim); } :host(.inverse) .error { color: var(--vp-secondary-fixed); } :host(.inverse) .btn { color: var(--color-on-brand); border-color: var(--vp-primary-fixed-dim); }
    @media (prefers-reduced-motion: reduce) { .spinner-border { animation: none; } }
  `
})
export class DashboardEstado {
  readonly cargando = input(false);
  readonly inverso = input(false);
  readonly error = input('');
  readonly icono = input('bi-bar-chart');
  readonly vacio = input('No hay reservas registradas en este periodo.');
  readonly sugerencia = input('Prueba con otro periodo.');
  readonly reintentar = output<void>();
}
