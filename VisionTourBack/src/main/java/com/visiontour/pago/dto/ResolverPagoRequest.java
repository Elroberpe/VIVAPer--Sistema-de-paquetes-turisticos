package com.visiontour.pago.dto;

import com.visiontour.pago.enums.DecisionResolucion;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Solicitud administrativa para resolver una reserva retenida (confirmar o cancelar sin abono).
 */
public record ResolverPagoRequest(
        @NotNull DecisionResolucion decision,
        @NotNull @Min(1) @Max(2) Integer numeroVersion,
        @NotBlank @Size(max = 500) String motivo,
        @Valid MovimientoVerificadoRequest movimiento
) {
}
