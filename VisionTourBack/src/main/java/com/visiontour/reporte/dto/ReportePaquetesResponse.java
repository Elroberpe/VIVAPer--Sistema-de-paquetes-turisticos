package com.visiontour.reporte.dto;

import java.util.List;

public record ReportePaquetesResponse(
        PeriodoReporteResponse periodo,
        List<FilaPaqueteReporte> filas,
        ResumenPaquetesReporte resumen
) {}