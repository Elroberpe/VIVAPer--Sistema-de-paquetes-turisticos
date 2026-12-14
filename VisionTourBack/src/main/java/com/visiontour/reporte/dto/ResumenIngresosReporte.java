package com.visiontour.reporte.dto;

import java.math.BigDecimal;

public record ResumenIngresosReporte(
        long cantidadCobros,
        BigDecimal totalIngresosBrutos,
        BigDecimal totalEgresosDevoluciones,
        BigDecimal ingresoNeto
) {}