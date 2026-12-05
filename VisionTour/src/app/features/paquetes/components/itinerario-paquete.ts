import { Component, input } from '@angular/core';
import { ItinerarioDiaResponse } from '../models/paquete-api';

@Component({
  selector: 'vp-itinerario-paquete',
  host: { '[class.booking-view]': 'presentacionReserva()' },
  templateUrl: './itinerario-paquete.html',
  styleUrls: ['./articulo-paquete.css', './itinerario-paquete.css']
})
export class ItinerarioPaquete {
  readonly presentacionReserva = input(false);
  readonly itinerario = input.required<ItinerarioDiaResponse[]>();
}
