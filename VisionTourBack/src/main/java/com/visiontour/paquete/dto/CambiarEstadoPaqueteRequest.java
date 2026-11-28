package com.visiontour.paquete.dto;

import com.visiontour.paquete.enums.EstadoPaquete;
import jakarta.validation.constraints.NotNull;

/**
 * Solicitud para cambiar el estado comercial de un paquete (PUBLICADO -> INACTIVO en Sprint 2).
 */
public record CambiarEstadoPaqueteRequest(
        @NotNull EstadoPaquete estado
) {
}
