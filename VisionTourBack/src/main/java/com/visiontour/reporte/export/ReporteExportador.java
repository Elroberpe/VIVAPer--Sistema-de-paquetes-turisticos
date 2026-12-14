package com.visiontour.reporte.export;

import com.visiontour.reporte.dto.ArchivoReporteResponse;
import com.visiontour.reporte.dto.ReporteTabular;
import com.visiontour.reporte.enums.FormatoReporte;

public interface ReporteExportador {
    FormatoReporte formatoSoportado();
    ArchivoReporteResponse exportar(ReporteTabular reporte);
}
