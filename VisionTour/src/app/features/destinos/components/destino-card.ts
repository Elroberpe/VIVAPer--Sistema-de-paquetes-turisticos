import { Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Destino } from '../models/destino';
import { DestinoImagen } from './destino-imagen';

@Component({
  selector: 'vp-destino-card',
  imports: [RouterLink, DestinoImagen],
  templateUrl: './destino-card.html',
  styleUrl: './destino-card.css'
})
export class DestinoCard {
  readonly destino = input.required<Destino>();
  readonly nivelTitulo = input<2 | 3>(3);
}
