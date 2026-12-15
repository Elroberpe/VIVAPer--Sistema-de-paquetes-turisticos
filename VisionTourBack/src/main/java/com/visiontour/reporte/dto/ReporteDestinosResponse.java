package com.visiontour.reporte.dto;

import java.util.List;

public record ReporteDestinosResponse(
        PeriodoReporteResponse periodo,
        List<FilaDestinoReporte> filas,
        ResumenDestinosReporte resumen
) {}