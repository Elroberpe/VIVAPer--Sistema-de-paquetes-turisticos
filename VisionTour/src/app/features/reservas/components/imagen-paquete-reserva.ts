import { Component, effect, inject, input, signal } from '@angular/core';
import { PaquetesRepository } from '../../paquetes/data-access/paquetes.repository';

@Component({
  selector: 'vp-imagen-paquete-reserva',
  template: `
    @if (imagen()) {
      <img [src]="imagen()" alt="" width="160" height="112" (error)="imagen.set(null)">
    } @else {
      <span role="img" aria-label="Imagen del paquete no disponible"><i class="bi bi-image" aria-hidden="true"></i></span>
    }
  `,
  styles: `
    :host { display: block; overflow: hidden; border-radius: var(--radius-control); background: var(--color-subtle); }
    img, span { width: 100%; height: 100%; }
    img { display: block; object-fit: cover; }
    span { display: grid; place-items: center; min-height: 112px; color: var(--color-text-muted); font-size: 28px; }
  `
})
export class ImagenPaqueteReserva {
  readonly ruta = input<string | null>(null);
  readonly imagen = signal<string | null>(null);
  private readonly paquetes = inject(PaquetesRepository);

  constructor() {
    effect(onCleanup => {
      this.imagen.set(null);
      const coincidencia = /^\/api\/paquetes\/(\d+)\/imagen$/.exec(this.ruta() ?? '');
      const id = Number(coincidencia?.[1]);
      if (!Number.isSafeInteger(id) || id <= 0) return;

      // Usa HttpClient para enviar la autenticación también si el paquete ya está inactivo.
      let url: string | null = null;
      const consulta = this.paquetes.obtenerImagenBlob(id).subscribe({
        next: archivo => { url = URL.createObjectURL(archivo); this.imagen.set(url); },
        error: () => this.imagen.set(null)
      });
      onCleanup(() => {
        consulta.unsubscribe();
        if (url) URL.revokeObjectURL(url);
      });
    });
  }
}
