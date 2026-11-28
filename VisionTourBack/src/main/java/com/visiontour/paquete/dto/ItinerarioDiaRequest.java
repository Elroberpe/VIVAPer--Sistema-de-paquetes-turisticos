package com.visiontour.paquete.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Descripción de actividades para un día del itinerario del paquete.
 */
public record ItinerarioDiaRequest(
        @NotNull @Positive Integer numeroDia,
        @NotBlank String descripcion
) {
}
