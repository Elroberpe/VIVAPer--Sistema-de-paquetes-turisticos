package com.visiontour.reporte.export;

import com.visiontour.reporte.dto.ArchivoReporteResponse;
import com.visiontour.reporte.dto.ReporteTabular;
import com.visiontour.reporte.enums.FormatoReporte;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Component
public class CsvReporteExportador implements ReporteExportador {

    private static final String MIME_CSV = "text/csv; charset=UTF-8";
    private static final DateTimeFormatter DATE_TIME_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd");

    @Override
    public FormatoReporte formatoSoportado() {
        return FormatoReporte.CSV;
    }

    @Override
    public ArchivoReporteResponse exportar(ReporteTabular reporte) {
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF'); // BOM UTF-8 para Excel en Windows

        List<String> encabezados = reporte.encabezados() == null ? List.of() : reporte.encabezados();
        escribirLineaCsv(sb, encabezados.stream().map(this::formatearCelda).toList());

        List<List<Object>> filas = reporte.filas() == null ? List.of() : reporte.filas();
        for (List<Object> fila : filas) {
            List<String> celdas = fila == null
                    ? List.of()
                    : fila.stream().map(this::formatearCelda).toList();
            escribirLineaCsv(sb, celdas);
        }

        if (reporte.filaTotales() != null && !reporte.filaTotales().isEmpty()) {
            List<String> totales = reporte.filaTotales().stream().map(this::formatearCelda).toList();
            escribirLineaCsv(sb, totales);
        }

        String baseName = (reporte.nombreHoja() == null || reporte.nombreHoja().isBlank())
                ? "reporte"
                : reporte.nombreHoja().toLowerCase().replaceAll("[^a-z0-9_-]+", "_");

        byte[] bytes = sb.toString().getBytes(StandardCharsets.UTF_8);
        return new ArchivoReporteResponse(bytes, MIME_CSV, baseName + ".csv");
    }

    private void escribirLineaCsv(StringBuilder sb, List<String> celdas) {
        for (int i = 0; i < celdas.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(escaparCsv(celdas.get(i)));
        }
        sb.append("\r\n");
    }

    private String formatearCelda(Object valor) {
        String texto;
        if (valor == null) {
            texto = "";
        } else if (valor instanceof BigDecimal bd) {
            texto = bd.setScale(2, RoundingMode.HALF_UP).toPlainString();
        } else if (valor instanceof LocalDateTime ldt) {
            texto = ldt.format(DATE_TIME_FMT);
        } else if (valor instanceof LocalDate ld) {
            texto = ld.format(DATE_FMT);
        } else {
            texto = valor.toString();
        }

        if (!texto.isEmpty()) {
            char primero = texto.charAt(0);
            if (primero == '=' || primero == '+' || primero == '-' || primero == '@'
                    || primero == '\t' || primero == '\r') {
                texto = "'" + texto;
            }
        }
        return texto;
    }

    private String escaparCsv(String valor) {
        if (valor == null) {
            return "";
        }
        boolean necesitaComillas = valor.indexOf(',') >= 0
                || valor.indexOf('"') >= 0
                || valor.indexOf('\n') >= 0
                || valor.indexOf('\r') >= 0;
        if (!necesitaComillas) {
            return valor;
        }
        return "\"" + valor.replace("\"", "\"\"") + "\"";
    }
}