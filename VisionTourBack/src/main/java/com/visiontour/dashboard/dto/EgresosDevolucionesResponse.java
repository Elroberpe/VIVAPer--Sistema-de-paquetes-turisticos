package com.visiontour.dashboard.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record EgresosDevolucionesResponse(
        int anio,
        int mes,
        String moneda,
        BigDecimal total,
        OffsetDateTime consultadoEn
) {
}