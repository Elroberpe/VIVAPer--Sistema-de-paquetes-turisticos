package com.visiontour.reserva.dto;

import com.visiontour.reserva.enums.ResultadoCierre;
import java.math.BigDecimal;

/**
 * Resultado interno del cálculo de cancelación devuelto por ReservaService al coordinador de flujo.
 */
public record ResultadoCancelacion(
        ResultadoCierre resultadoCierre,
        boolean requiereDevolucion,
        int porcentajeAplicado,
        BigDecimal montoDevuelto,
        boolean esRetenidaConAbono
) {
}
