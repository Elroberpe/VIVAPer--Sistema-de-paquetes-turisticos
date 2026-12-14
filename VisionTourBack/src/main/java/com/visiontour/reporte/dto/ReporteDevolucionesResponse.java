package com.visiontour.reporte.dto;

import java.util.List;

public record ReporteDevolucionesResponse(
        PeriodoReporteResponse periodo,
        List<FilaDevolucionReporte> filas,
        ResumenDevolucionesReporte resumen
) {}