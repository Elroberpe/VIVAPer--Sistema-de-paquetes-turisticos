package com.visiontour.paquete.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;

/**
 * Datos para registrar una salida programada en un paquete turístico.
 */
public record SalidaProgramadaRequest(
        @NotNull LocalDate fechaSalida,
        @NotNull @Positive Integer cuposTotales
) {
}
