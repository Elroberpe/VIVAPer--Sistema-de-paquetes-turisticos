import { Component, input } from '@angular/core';
import { ServicioIncluidoResponse } from '../models/paquete-api';

@Component({
  selector: 'vp-servicios-incluidos',
  templateUrl: './servicios-incluidos.html',
  styleUrls: ['./articulo-paquete.css', './servicios-incluidos.css']
})
export class ServiciosIncluidos {
  readonly servicios = input.required<ServicioIncluidoResponse[]>();
}
