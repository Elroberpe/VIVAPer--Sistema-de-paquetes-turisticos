package com.visiontour.paquete.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Referencia a una asociación proveedor-servicio existente a incluir en el paquete.
 */
public record PaqueteServicioRequest(
        @NotNull @Positive Long proveedorServicioId
) {
}
