package com.visiontour.reporte.export;

import com.visiontour.reporte.dto.ArchivoReporteResponse;
import com.visiontour.reporte.dto.ReporteTabular;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CsvReporteExportadorTests {

    private final CsvReporteExportador exportador = new CsvReporteExportador();

    @Test
    void exportar_incluyeBomUtf8EscapaComillasYSaneaFormulas() {
        ReporteTabular tabular = new ReporteTabular(
                "Pagos 2026-12",
                "Reporte Mensual de Pagos",
                "Periodo: 12/2026",
                List.of("Observación", "Monto"),
                List.of(
                        List.of("=SUM(A1:A2)", new BigDecimal("100.00")),
                        List.of("+123, \"texto\"", new BigDecimal("50.00"))
                ),
                List.of("TOTAL", new BigDecimal("150.00"))
        );

        ArchivoReporteResponse archivo = exportador.exportar(tabular);
        String contenido = new String(archivo.contenido(), StandardCharsets.UTF_8);

        assertTrue(contenido.startsWith("\uFEFF"), "Debe iniciar con BOM UTF-8");
        assertTrue(contenido.contains("'=SUM(A1:A2)"));
        assertTrue(contenido.contains("\"'+123, \"\"texto\"\"\""), "Debe sanear '+' y escapar comas/comillas");
        assertEquals("text/csv; charset=UTF-8", archivo.tipoMime());
    }
}