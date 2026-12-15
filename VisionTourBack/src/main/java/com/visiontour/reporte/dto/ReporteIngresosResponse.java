package com.visiontour.reporte.dto;

import java.util.List;

public record ReporteIngresosResponse(
        PeriodoReporteResponse periodo,
        List<FilaIngresoReporte> filas,
        ResumenIngresosReporte resumen
) {}