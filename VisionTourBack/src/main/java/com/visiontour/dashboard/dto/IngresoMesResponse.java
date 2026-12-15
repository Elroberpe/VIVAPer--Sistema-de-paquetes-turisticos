package com.visiontour.dashboard.dto;

import java.math.BigDecimal;

/**
 * Representa el ingreso confirmado de un mes calendario (1 a 12).
 * El campo total es null cuando el mes pertenece al futuro respecto a la consulta.
 */
public record IngresoMesResponse(
        int mes,
        BigDecimal total
) {
}
