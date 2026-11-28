package com.visiontour.pago.dto;

import com.visiontour.pago.enums.CuentaReceptora;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Datos del movimiento bancario real verificado por el administrador al aprobar un pago.
 */
public record MovimientoVerificadoRequest(
        @NotNull CuentaReceptora cuentaReceptora,
        @NotBlank @Size(max = 100) String referenciaOperacion,
        @NotNull @Positive @Digits(integer = 10, fraction = 2) BigDecimal importeVerificado
) {
}
