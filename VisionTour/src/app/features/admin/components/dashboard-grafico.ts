import { Component, computed, input, signal } from '@angular/core';
import { CurrencyPipe, DecimalPipe } from '@angular/common';
import { MESES_DASHBOARD, periodoEnPeru } from '../models/dashboard';

// Gráfico SVG reutilizable para series mensuales (ingresos en línea o reservas en barras) con tabla accesible.
@Component({
  selector: 'vp-dashboard-grafico',
  imports: [CurrencyPipe, DecimalPipe],
  templateUrl: './dashboard-grafico.html',
  styleUrl: './dashboard-grafico.css'
})
export class DashboardGrafico {
  readonly id = input.required<string>();
  readonly titulo = input.required<string>();
  readonly valores = input.required<(number | null)[]>();
  readonly anio = input.required<number>();
  readonly consultadoEn = input.required<string>();
  readonly moneda = input(false);
  readonly seleccionado = signal<number | null>(null);
  readonly meses = MESES_DASHBOARD;

  // Calcula un techo redondeado en 4 divisiones para las líneas guía del eje Y.
  readonly maximo = computed(() => {
    const mayor = Math.max(1, ...this.valores().map(valor => valor ?? 0));
    const unidad = Math.max(this.moneda() ? 1000 : 1, 10 ** Math.floor(Math.log10(mayor / 4)));
    const paso = Math.ceil(mayor / 4 / unidad) * unidad;
    return paso * 4;
  });

  // Convierte los 12 meses a coordenadas (x, y) dentro del viewBox 620x250.
  readonly puntos = computed(() =>
    this.valores().map((valor, index) => ({
      mes: index + 1,
      valor,
      x: 62 + index * 48,
      y: 210 - (valor ?? 0) / this.maximo() * 175
    }))
  );

  readonly lineas = computed(() =>
    [0, 1, 2, 3, 4].map(index => ({
      y: 210 - index * 43.75,
      texto: this.etiqueta(this.maximo() * index / 4)
    }))
  );

  // Construye el trazo continuo omitiendo meses futuros (valor null).
  readonly trazado = computed(() => {
    let abierto = false;
    return this.puntos().map(punto => {
      if (punto.valor === null) {
        abierto = false;
        return '';
      }
      const comando = abierto ? 'L' : 'M';
      abierto = true;
      return `${comando}${punto.x},${punto.y}`;
    }).join(' ');
  });

  readonly relleno = computed(() => {
    const visibles = this.puntos().filter(punto => punto.valor !== null);
    return visibles.length
      ? `M${visibles[0].x},210 ${visibles.map(punto => `L${punto.x},${punto.y}`).join(' ')} L${visibles.at(-1)!.x},210 Z`
      : '';
  });

  // Muestra el mes enfocado por el usuario o, por defecto, el último mes con datos.
  readonly destacado = computed(() => {
    const seleccionado = this.seleccionado();
    if (seleccionado !== null && this.puntos()[seleccionado]?.valor !== null) {
      return this.puntos()[seleccionado];
    }
    return this.puntos().filter(punto => punto.valor !== null).at(-1);
  });

  readonly periodoActual = computed(() => periodoEnPeru(new Date(this.consultadoEn())));
  readonly tieneActividad = computed(() => this.valores().some(valor => valor !== null && valor > 0));

  esParcial(mes: number) {
    const hoy = this.periodoActual();
    return hoy.anio === this.anio() && hoy.mes === mes;
  }

  etiqueta(valor: number) {
    return `${this.moneda() ? 'S/ ' : ''}${new Intl.NumberFormat('es-PE', { notation: 'compact', maximumFractionDigits: 1 }).format(valor)}`;
  }

  describir(mes: number, valor: number | null) {
    const detalle = valor === null
      ? 'sin datos, mes futuro'
      : this.moneda()
        ? new Intl.NumberFormat('es-PE', { style: 'currency', currency: 'PEN' }).format(valor)
        : `${valor} reservas`;
    return `${this.meses[mes - 1]}: ${detalle}${this.esParcial(mes) ? ', mes en curso, acumulado parcial' : ''}`;
  }
}
