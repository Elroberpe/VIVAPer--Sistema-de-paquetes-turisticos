package com.visiontour.dashboard.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record IngresosConfirmadosResponse(
        int anio,
        int mes,
        String moneda,
        BigDecimal total,
        OffsetDateTime consultadoEn
) {
}