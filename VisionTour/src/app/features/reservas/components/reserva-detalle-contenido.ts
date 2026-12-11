import { Component, computed, input } from '@angular/core';
import { CurrencyPipe, DatePipe, NgTemplateOutlet } from '@angular/common';
import { ReservaDetalleResponse } from '../models/reserva';
import {
  ETIQUETAS_ESTADO_DEVOLUCION,
  ETIQUETAS_ESTADO_PAGO,
  ETIQUETAS_ESTADO_RESERVA,
  ETIQUETAS_METODO_PAGO,
  ETIQUETAS_RESULTADO_CIERRE,
  claseEstadoDevolucion,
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
  // En vista cliente solo exponemos el estado de devolución cuando ya está COMPLETADA; en admin mostramos ambos.
  readonly estadoDevolucionHeader = computed(() => {
    const r = this.reserva();
    if (this.vistaCliente()) {
      return r.devolucion?.estado === 'COMPLETADA' ? 'COMPLETADA' as const : null;
    }
    return r.detalleAdministrativo?.devolucionAdmin?.estado ?? null;
  });
  readonly etiquetasReserva = ETIQUETAS_ESTADO_RESERVA;
  readonly etiquetasPago = ETIQUETAS_ESTADO_PAGO;
  readonly etiquetasDevolucion = ETIQUETAS_ESTADO_DEVOLUCION;
  readonly etiquetasMetodo = ETIQUETAS_METODO_PAGO;
  readonly etiquetasCierre = ETIQUETAS_RESULTADO_CIERRE;
  readonly claseReserva = claseEstadoReserva;
  readonly clasePago = claseEstadoPago;
  readonly claseDevolucion = claseEstadoDevolucion;

  iconoEstadoPago(estado: string): string {
    switch (estado) {
      case 'APROBADO': return 'bi-check-circle';
      case 'RECHAZADO': return 'bi-exclamation-circle';
      case 'DEVUELTO': return 'bi-arrow-counterclockwise';
      default: return 'bi-clock';
    }
  }
}
