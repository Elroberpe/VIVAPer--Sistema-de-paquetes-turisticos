package com.visiontour.reporte.dto;

import java.util.List;

public record ReportePagosResponse(
        PeriodoReporteResponse periodo,
        List<FilaPagoReporte> filas,
        ResumenPagosReporte resumen
) {}