package com.visiontour.pago.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Solicitud administrativa para observar la versión vigente de un comprobante con motivo público.
 */
public record ObservarPagoRequest(
        @NotBlank @Size(max = 500) String motivo,
        boolean requiereRevisionManual,
        @NotNull @Min(1) @Max(2) Integer numeroVersion
) {
}
