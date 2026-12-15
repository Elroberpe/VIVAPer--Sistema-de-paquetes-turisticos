package com.visiontour.reporte.dto;

import java.util.List;

public record ReporteTabular(
        String nombreHoja,
        String titulo,
        String subtituloPeriodo,
        List<String> encabezados,
        List<List<Object>> filas,
        List<Object> filaTotales
) {}
