package com.visiontour.reserva.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Datos de entrada para cancelar una reserva confirmada o retenida con abono recibido.
 */
public record CancelarReservaRequest(
        @NotBlank(message = "El motivo de cancelación es obligatorio.")
        @Size(max = 500, message = "El motivo de cancelación no debe superar los 500 caracteres.")
        String motivo,

        // Obligatorio (> 0) solo en reservas retenidas con abono; debe omitirse (null) en reservas confirmadas.
        @DecimalMin(value = "0.00", inclusive = false, message = "El monto a devolver debe ser mayor a 0.")
        @Digits(integer = 10, fraction = 2, message = "El monto a devolver debe tener como máximo 10 enteros y 2 decimales.")
        BigDecimal montoDevolucion
) {
}
