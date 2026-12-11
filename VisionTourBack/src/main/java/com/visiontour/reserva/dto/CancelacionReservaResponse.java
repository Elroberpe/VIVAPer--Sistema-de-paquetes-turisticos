package com.visiontour.reserva.dto;

import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.reserva.enums.EstadoReserva;
import com.visiontour.reserva.enums.ResultadoCierre;
import java.math.BigDecimal;

/**
 * Respuesta administrativa al ejecutar la cancelación de una reserva (PATCH /api/reservas/{id}/cancelar).
 */
public record CancelacionReservaResponse(
        Long reservaId,
        EstadoReserva estadoReserva,
        EstadoPago estadoPago,
        ResultadoCierre resultadoCierre,
        boolean requiereDevolucion,
        Integer porcentajeAplicado,
        BigDecimal montoDevuelto
) {
}
