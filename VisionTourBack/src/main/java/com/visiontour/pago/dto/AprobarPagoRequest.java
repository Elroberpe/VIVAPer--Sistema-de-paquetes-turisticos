package com.visiontour.pago.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Solicitud administrativa para aprobar la versión vigente de un comprobante.
 */
public record AprobarPagoRequest(
        @NotNull @Min(1) @Max(2) Integer numeroVersion,
        @NotNull @Valid MovimientoVerificadoRequest movimiento
) {
}
