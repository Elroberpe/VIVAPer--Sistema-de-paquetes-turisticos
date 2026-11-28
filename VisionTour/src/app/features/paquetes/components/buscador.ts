import { Component, effect, inject, input } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { toSignal } from '@angular/core/rxjs-interop';
import { catchError, of } from 'rxjs';
import { DestinosRepository } from '../../destinos/data-access/destinos.repository';
import { PaquetePublicoFiltroRequest } from '../models/paquete-api';

// Buscador conectado a los destinos públicos reales y a los filtros del catálogo Sprint 2.
@Component({ selector: 'vp-buscador', imports: [ReactiveFormsModule], templateUrl: './buscador.html', styleUrl: './buscador.css' })
export class Buscador {
  readonly filtros = input<PaquetePublicoFiltroRequest>({});
  private readonly router = inject(Router);
  readonly destinos = toSignal(inject(DestinosRepository).listarPublicos().pipe(catchError(() => of([]))), { initialValue: [] });
  readonly form = inject(FormBuilder).nonNullable.group({
    buscar: ['', [Validators.maxLength(150)]],
    destinoId: [''],
    precioMax: ['', [Validators.min(0)]]
  });

  constructor() {
    effect(() => {
      const f = this.filtros();
      this.form.patchValue({
        buscar: f.buscar ?? '',
        destinoId: f.destinoId !== undefined ? String(f.destinoId) : '',
        precioMax: f.precioMax !== undefined ? String(f.precioMax) : ''
      }, { emitEvent: false });
    });
  }

  buscar() {
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    const valores = this.form.getRawValue();
    const destino = Number(valores.destinoId);
    const max = Number(valores.precioMax);
    void this.router.navigate(['/paquetes'], {
      queryParams: {
        buscar: valores.buscar.trim() || null,
        destinoId: valores.destinoId && Number.isSafeInteger(destino) && destino > 0 ? destino : null,
        precioMax: valores.precioMax && Number.isFinite(max) && max >= 0 ? max : null
      }
    });
  }
}
