package com.visiontour.reserva.dto;

import com.visiontour.pago.enums.MetodoPago;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/**
 * Solicitud de creación de reserva enviada por un cliente junto con su comprobante.
 */
public record CrearReservaRequest(
        @NotNull @Positive Long salidaId,
        @NotNull @Positive Integer cantidadPersonas,
        @NotNull @Positive @Digits(integer = 8, fraction = 2) BigDecimal precioUnitarioConsultado,
        @NotNull MetodoPago metodoPago
) {
}
