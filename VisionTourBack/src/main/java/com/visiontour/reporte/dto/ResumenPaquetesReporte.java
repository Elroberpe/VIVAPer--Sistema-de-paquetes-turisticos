package com.visiontour.reporte.dto;

import java.math.BigDecimal;

public record ResumenPaquetesReporte(
        long totalPaquetes,
        long totalViajerosConfirmados,
        BigDecimal totalIngresosGenerados
) {}