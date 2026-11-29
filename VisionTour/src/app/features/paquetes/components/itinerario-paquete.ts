import { Component, input } from '@angular/core';
import { ItinerarioDiaResponse } from '../models/paquete-api';

@Component({
  selector: 'vp-itinerario-paquete',
  templateUrl: './itinerario-paquete.html',
  styleUrls: ['./articulo-paquete.css', './itinerario-paquete.css']
})
export class ItinerarioPaquete {
  readonly itinerario = input.required<ItinerarioDiaResponse[]>();
}
