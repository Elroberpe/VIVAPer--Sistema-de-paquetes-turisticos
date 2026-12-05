import { Component, computed, input } from '@angular/core';
import { CurrencyPipe, DatePipe, NgTemplateOutlet } from '@angular/common';
import { ReservaDetalleResponse } from '../models/reserva';
import {
  ETIQUETAS_ESTADO_PAGO,
  ETIQUETAS_ESTADO_RESERVA,
  ETIQUETAS_METODO_PAGO,
  ETIQUETAS_RESULTADO_CIERRE,
  claseEstadoPago,
  claseEstadoReserva
} from '../models/reserva-presentacion';
import { ImagenPaqueteReserva } from './imagen-paquete-reserva';
import { ServiciosIncluidos } from '../../paquetes/components/servicios-incluidos';
import { ItinerarioPaquete } from '../../paquetes/components/itinerario-paquete';

@Component({
  selector: 'vp-reserva-detalle-contenido',
  imports: [CurrencyPipe, DatePipe, NgTemplateOutlet, ImagenPaqueteReserva, ServiciosIncluidos, ItinerarioPaquete],
  host: { '[class.client-layout]': 'vistaCliente()' },
  templateUrl: './reserva-detalle-contenido.html',
  styleUrl: './reserva-detalle-contenido.css'
})
export class ReservaDetalleContenido {
  readonly reserva = input.required<ReservaDetalleResponse>();
  readonly vistaCliente = input(false);
  readonly comprobanteUrl = input<string | null>(null);
  readonly cargandoComprobante = input(false);
  readonly errorCargaComprobante = input('');
  readonly numeroVersion = input<number | null>(null);
  readonly comprobanteExpandido = input(false);

  readonly versionMostrada = computed(() => this.numeroVersion() ?? this.reserva().numeroVersion);
  readonly comprobanteMostrado = computed(() => this.reserva().detalleAdministrativo?.historialPago.versiones.find(version => version.numeroVersion === this.versionMostrada()));
  readonly etiquetasReserva = ETIQUETAS_ESTADO_RESERVA;
  readonly etiquetasPago = ETIQUETAS_ESTADO_PAGO;
  readonly etiquetasMetodo = ETIQUETAS_METODO_PAGO;
  readonly etiquetasCierre = ETIQUETAS_RESULTADO_CIERRE;
  readonly claseReserva = claseEstadoReserva;
  readonly clasePago = claseEstadoPago;

  iconoEstadoPago(estado: string): string {
    switch (estado) {
      case 'APROBADO': return 'bi-check-circle';
      case 'RECHAZADO': return 'bi-exclamation-circle';
      case 'DEVUELTO': return 'bi-arrow-counterclockwise';
      default: return 'bi-clock';
    }
  }
}
