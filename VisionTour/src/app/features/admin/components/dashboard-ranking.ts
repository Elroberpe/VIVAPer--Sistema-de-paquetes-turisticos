import { Component, computed, input } from '@angular/core';
import { ElementoRankingDashboard } from '../models/dashboard';

// Renderiza un ranking horizontal de hasta 5 elementos respetando el orden del servidor.
@Component({
  selector: 'vp-dashboard-ranking',
  template: `
    <ol class="ranking">
      @for (item of items(); track item.id; let posicion = $index) {
        <li><span class="position" [class.first]="posicion === 0">{{ posicion + 1 < 10 ? '0' : '' }}{{ posicion + 1 }}</span>
          <div class="rank-main"><div class="rank-label"><span>{{ item.nombre }}</span><strong>{{ item.cantidadReservas }} <small>{{ item.cantidadReservas === 1 ? 'reserva' : 'reservas' }}</small></strong></div>
            <div class="rank-track" aria-hidden="true"><span [style.width.%]="item.cantidadReservas / maximo() * 100" [class.terracotta]="destinos()"></span></div>
          </div>
        </li>
      }
    </ol>
  `,
  styles: `
    :host { display: block; } .ranking { display: grid; gap: 24px; list-style: none; padding: 4px 0 0; margin: 0; }
    li { display: flex; align-items: center; gap: 15px; min-width: 0; } .position { width: 30px; height: 32px; flex-shrink: 0; display: grid; place-items: center; border-radius: 8px; background: var(--color-subtle); color: var(--color-text-muted); font-size: 11px; font-weight: 600; font-variant-numeric: tabular-nums; }
    .position.first { background: var(--vp-primary-fixed); color: var(--vp-on-primary-fixed-variant); } .rank-main { flex: 1; min-width: 0; } .rank-label { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; font-size: 12px; }
    .rank-label > span { font-weight: 500; overflow-wrap: anywhere; } strong { flex-shrink: 0; font-size: 13px; font-variant-numeric: tabular-nums; } small { font-size: 10px; font-weight: 400; color: var(--color-text-muted); }
    .rank-track { height: 5px; background: var(--color-subtle); border-radius: 10px; margin-top: 10px; overflow: hidden; } .rank-track > span { display: block; height: 100%; border-radius: inherit; background: var(--color-brand); } .rank-track > span.terracotta { background: var(--color-action); }
    @media (width < 450px) { li { gap: 10px; } .rank-label { font-size: 11px; gap: 8px; } strong { font-size: 12px; } }
  `
})
export class DashboardRanking {
  readonly items = input.required<ElementoRankingDashboard[]>();
  readonly destinos = input(false);
  // Toma el máximo para escalar las barras proporcionalmente sin dividir por cero.
  readonly maximo = computed(() => Math.max(1, ...this.items().map(item => item.cantidadReservas)));
}
