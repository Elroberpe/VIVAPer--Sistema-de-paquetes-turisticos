import { Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';

@Component({
  selector: 'vp-banner-pagina',
  imports: [RouterLink],
  templateUrl: './banner-pagina.html',
  styleUrl: './banner-pagina.css'
})
export class BannerPagina {
  readonly titulo = input.required<string>();
  readonly descripcion = input.required<string>();
  readonly pagina = input.required<string>();
}
