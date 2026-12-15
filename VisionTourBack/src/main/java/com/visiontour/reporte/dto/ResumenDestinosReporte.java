package com.visiontour.reporte.dto;

import java.math.BigDecimal;

public record ResumenDestinosReporte(
        long totalDestinos,
        long totalViajerosConfirmados,
        BigDecimal totalIngresosGenerados
) {}