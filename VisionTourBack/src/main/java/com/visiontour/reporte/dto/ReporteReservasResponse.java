package com.visiontour.reporte.dto;

import java.util.List;

public record ReporteReservasResponse(
        PeriodoReporteResponse periodo,
        List<FilaReservaReporte> filas,
        ResumenReservasReporte resumen
) {}