package com.visiontour.pago.dto;

import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.pago.enums.MetodoPago;
import java.time.LocalDateTime;

/**
 * Resumen de pago compartido con el módulo de Reservas para construir listados y detalles.
 */
public record PagoResumenResponse(
        Long id,
        MetodoPago metodoPago,
        EstadoPago estadoPago,
        LocalDateTime fechaEnvio,
        int numeroVersion,
        String motivoObservacion
) {
}
