import { Component, effect, input, signal } from '@angular/core';
import { CurrencyPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { PaqueteResumenResponse } from '../models/paquete-api';

@Component({ selector: 'vp-paquete-card', imports: [CurrencyPipe, RouterLink], templateUrl: './paquete-card.html', styleUrl: './paquete-card.css' })
export class PaqueteCard {
  readonly paquete = input.required<PaqueteResumenResponse>();
  readonly contexto = input<Record<string, string | number | undefined>>({});
  readonly imagenFallida = signal(false);

  constructor() {
    // Reinicia el estado de fallback si cambia el paquete mostrado en la tarjeta.
    effect(() => { this.paquete().imagenPrincipal; this.imagenFallida.set(false); });
  }
}
