package com.visiontour.dashboard.dto;

import java.math.BigDecimal;

public record IndicadoresFinancierosResponse(
        BigDecimal ingresosAprobados,
        BigDecimal ingresosRetenidos,
        BigDecimal ingresosBrutos,
        BigDecimal devolucionesRealizadas,
        BigDecimal ingresosNetos
) {
}