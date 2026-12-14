package com.visiontour.reporte.dto;

import java.math.BigDecimal;

public record ResumenDevolucionesReporte(
        long totalDevoluciones,
        BigDecimal totalDevueltoCompletadas,
        BigDecimal totalPendientePorTransferir
) {}