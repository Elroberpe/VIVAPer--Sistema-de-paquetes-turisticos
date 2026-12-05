package com.visiontour.pago.dto;

import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.pago.enums.MetodoPago;
import com.visiontour.reserva.enums.EstadoReserva;
import java.time.LocalDateTime;

/**
 * Respuesta conjunta devuelta al aprobar, observar, reenviar o resolver un pago.
 */
public record PagoRevisionResponse(
        Long reservaId,
        EstadoReserva estadoReserva,
        EstadoPago estadoPago,
        MetodoPago metodoPago,
        int numeroVersion,
        LocalDateTime fechaVencimientoCorreccion,
        boolean reenvioUtilizado,
        boolean requiereRevisionManual,
        boolean permiteReenvio
) {
}
