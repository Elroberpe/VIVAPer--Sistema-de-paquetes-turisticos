package com.visiontour.reporte.dto;

public record ResumenPagosReporte(
        long totalPagos,
        long aprobados,
        long enRevision,
        long rechazados
) {}