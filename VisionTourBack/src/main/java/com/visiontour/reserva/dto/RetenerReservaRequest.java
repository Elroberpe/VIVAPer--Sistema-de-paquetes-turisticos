package com.visiontour.reserva.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Solicitud administrativa para retener una reserva abierta con motivo obligatorio.
 */
public record RetenerReservaRequest(
        @NotBlank @Size(max = 500) String motivo
) {
}
