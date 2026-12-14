package com.visiontour.reporte.export;

import com.visiontour.reporte.dto.ArchivoReporteResponse;
import com.visiontour.reporte.dto.ReporteTabular;
import com.visiontour.reporte.enums.FormatoReporte;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Component
public class ExcelReporteExportador implements ReporteExportador {

    private static final String MIME_XLSX =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final DateTimeFormatter DATE_TIME_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd");

    @Override
    public FormatoReporte formatoSoportado() {
        return FormatoReporte.XLSX;
    }

    @Override
    public ArchivoReporteResponse exportar(ReporteTabular reporte) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            String sheetName = sanearNombreHoja(reporte.nombreHoja());
            Sheet sheet = wb.createSheet(sheetName);

            CellStyle boldStyle = crearEstiloNegrita(wb, false);
            CellStyle headerStyle = crearEstiloEncabezado(wb);
            CellStyle currencyStyle = crearEstiloMoneda(wb, false);
            CellStyle totalCurrencyStyle = crearEstiloMoneda(wb, true);
            CellStyle totalTextStyle = crearEstiloNegrita(wb, true);

            int rowIdx = 0;

            Row tituloRow = sheet.createRow(rowIdx++);
            Cell tituloCell = tituloRow.createCell(0);
            tituloCell.setCellValue(sanearTextoFormula(reporte.titulo()));
            tituloCell.setCellStyle(boldStyle);

            if (reporte.subtituloPeriodo() != null && !reporte.subtituloPeriodo().isBlank()) {
                Row subRow = sheet.createRow(rowIdx++);
                Cell subCell = subRow.createCell(0);
                subCell.setCellValue(sanearTextoFormula(reporte.subtituloPeriodo()));
            }

            rowIdx++; // Fila en blanco antes de encabezados

            List<String> encabezados = reporte.encabezados() == null ? List.of() : reporte.encabezados();
            Row headerRow = sheet.createRow(rowIdx++);
            for (int c = 0; c < encabezados.size(); c++) {
                Cell cell = headerRow.createCell(c);
                cell.setCellValue(sanearTextoFormula(encabezados.get(c)));
                cell.setCellStyle(headerStyle);
            }

            List<List<Object>> filas = reporte.filas() == null ? List.of() : reporte.filas();
            for (List<Object> fila : filas) {
                Row r = sheet.createRow(rowIdx++);
                escribirValoresFila(r, fila, currencyStyle, boldStyle, false);
            }

            if (reporte.filaTotales() != null && !reporte.filaTotales().isEmpty()) {
                Row totalRow = sheet.createRow(rowIdx);
                escribirValoresFila(totalRow, reporte.filaTotales(), totalCurrencyStyle, totalTextStyle, true);
            }

            for (int c = 0; c < encabezados.size(); c++) {
                sheet.autoSizeColumn(c);
                int currentWidth = sheet.getColumnWidth(c);
                int maxWidth = 45 * 256;
                if (currentWidth > maxWidth) {
                    sheet.setColumnWidth(c, maxWidth);
                }
            }

            wb.write(out);
            String baseName = sanearNombreArchivo(
                    reporte.nombreHoja() != null ? reporte.nombreHoja() : "reporte"
            );
            return new ArchivoReporteResponse(out.toByteArray(), MIME_XLSX, baseName + ".xlsx");
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo generar el archivo Excel (.xlsx)", e);
        }
    }

    private void escribirValoresFila(
            Row row,
            List<Object> valores,
            CellStyle monedaStyle,
            CellStyle textoDestacadoStyle,
            boolean esTotal
    ) {
        if (valores == null) {
            return;
        }
        for (int c = 0; c < valores.size(); c++) {
            Object val = valores.get(c);
            Cell cell = row.createCell(c);
            if (val == null) {
                cell.setCellValue("");
                if (esTotal) {
                    cell.setCellStyle(textoDestacadoStyle);
                }
            } else if (val instanceof BigDecimal bd) {
                cell.setCellValue(bd.doubleValue());
                cell.setCellStyle(monedaStyle);
            } else if (val instanceof Long l) {
                cell.setCellValue(l.doubleValue());
                if (esTotal) {
                    cell.setCellStyle(textoDestacadoStyle);
                }
            } else if (val instanceof Integer i) {
                cell.setCellValue(i.doubleValue());
                if (esTotal) {
                    cell.setCellStyle(textoDestacadoStyle);
                }
            } else if (val instanceof LocalDateTime ldt) {
                cell.setCellValue(sanearTextoFormula(ldt.format(DATE_TIME_FMT)));
                if (esTotal) {
                    cell.setCellStyle(textoDestacadoStyle);
                }
            } else if (val instanceof LocalDate ld) {
                cell.setCellValue(sanearTextoFormula(ld.format(DATE_FMT)));
                if (esTotal) {
                    cell.setCellStyle(textoDestacadoStyle);
                }
            } else {
                cell.setCellValue(sanearTextoFormula(val.toString()));
                if (esTotal) {
                    cell.setCellStyle(textoDestacadoStyle);
                }
            }
        }
    }

    private CellStyle crearEstiloNegrita(Workbook wb, boolean conFondoSuave) {
        CellStyle style = wb.createCellStyle();
        Font font = wb.createFont();
        font.setBold(true);
        style.setFont(font);
        if (conFondoSuave) {
            style.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        }
        return style;
    }

    private CellStyle crearEstiloEncabezado(Workbook wb) {
        CellStyle style = wb.createCellStyle();
        Font font = wb.createFont();
        font.setBold(true);
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return style;
    }

    private CellStyle crearEstiloMoneda(Workbook wb, boolean esTotal) {
        CellStyle style = wb.createCellStyle();
        style.setDataFormat(wb.createDataFormat().getFormat("\"S/ \"#,##0.00"));
        if (esTotal) {
            Font font = wb.createFont();
            font.setBold(true);
            style.setFont(font);
            style.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        }
        return style;
    }

    private String sanearTextoFormula(String texto) {
        if (texto == null || texto.isEmpty()) {
            return "";
        }
        char primero = texto.charAt(0);
        if (primero == '=' || primero == '+' || primero == '-' || primero == '@'
                || primero == '\t' || primero == '\r') {
            return "'" + texto;
        }
        return texto;
    }

    private String sanearNombreHoja(String nombre) {
        String base = (nombre == null || nombre.isBlank()) ? "Reporte" : nombre;
        String limpio = base.replaceAll("[\\\\/?*\\[\\]:]", "_");
        return limpio.length() > 31 ? limpio.substring(0, 31) : limpio;
    }

    private String sanearNombreArchivo(String nombre) {
        return nombre.toLowerCase().replaceAll("[^a-z0-9_-]+", "_");
    }
}