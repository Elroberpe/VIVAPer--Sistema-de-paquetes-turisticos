package com.visiontour.reporte.export;

import com.visiontour.reporte.dto.ArchivoReporteResponse;
import com.visiontour.reporte.dto.ReporteTabular;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExcelReporteExportadorTests {

    private final ExcelReporteExportador exportador = new ExcelReporteExportador();

    @Test
    void exportar_generaXlsxValidoConEncabezadosFilasYTotales() throws IOException {
        ReporteTabular tabular = new ReporteTabular(
                "Ingresos 2026-12",
                "Reporte Mensual de Ingresos",
                "Periodo: 12/2026",
                List.of("Cliente", "Monto"),
                List.of(List.of("=cmd|'/C calc'!A0", new BigDecimal("250.50"))),
                List.of("TOTAL", new BigDecimal("250.50"))
        );

        ArchivoReporteResponse archivo = exportador.exportar(tabular);
        assertNotNull(archivo.contenido());
        assertTrue(archivo.contenido().length > 0);

        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(archivo.contenido()))) {
            Sheet sheet = wb.getSheetAt(0);
            assertNotNull(sheet);

            Row headerRow = sheet.getRow(3);
            assertEquals("Cliente", headerRow.getCell(0).getStringCellValue());
            assertEquals("Monto", headerRow.getCell(1).getStringCellValue());

            Row dataRow = sheet.getRow(4);
            assertTrue(dataRow.getCell(0).getStringCellValue().startsWith("'"));
            assertEquals(250.50, dataRow.getCell(1).getNumericCellValue(), 0.001);

            Row totalRow = sheet.getRow(5);
            assertEquals("TOTAL", totalRow.getCell(0).getStringCellValue());
            assertEquals(250.50, totalRow.getCell(1).getNumericCellValue(), 0.001);
        }
    }

    @Test
    void exportar_reporteVacioGeneraEncabezadosSinError() throws IOException {
        ReporteTabular vacio = new ReporteTabular(
                "Vacio 2026-12",
                "Sin movimientos",
                "Periodo: 12/2026",
                List.of("Columna A", "Columna B"),
                List.of(),
                List.of("TOTAL", BigDecimal.ZERO)
        );

        ArchivoReporteResponse archivo = exportador.exportar(vacio);
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(archivo.contenido()))) {
            assertEquals(1, wb.getNumberOfSheets());
            assertEquals("Columna A", wb.getSheetAt(0).getRow(3).getCell(0).getStringCellValue());
        }
    }
}