package com.visiontour.reporte.controller;

import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.reporte.dto.ArchivoReporteResponse;
import com.visiontour.reporte.dto.ReporteDestinosResponse;
import com.visiontour.reporte.dto.ReporteDevolucionesResponse;
import com.visiontour.reporte.dto.ReporteIngresosResponse;
import com.visiontour.reporte.dto.ReportePagosResponse;
import com.visiontour.reporte.dto.ReportePaquetesResponse;
import com.visiontour.reporte.dto.ReporteReservasResponse;
import com.visiontour.reporte.enums.FormatoReporte;
import com.visiontour.reporte.enums.TipoReporte;
import com.visiontour.reporte.service.ReporteService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;

@RestController
@RequestMapping("/api/admin/reportes")
@PreAuthorize("hasRole('ADMIN')")
@Validated
public class ReporteController {

    private final ReporteService reporteService;

    public ReporteController(ReporteService reporteService) {
        this.reporteService = reporteService;
    }

    @GetMapping("/ingresos")
    public ResponseEntity<ReporteIngresosResponse> obtenerIngresos(
            @RequestParam @Min(2020) @Max(2100) int anio,
            @RequestParam @Min(1) @Max(12) int mes
    ) {
        return ResponseEntity.ok(reporteService.obtenerReporteIngresos(anio, mes));
    }

    @GetMapping("/devoluciones")
    public ResponseEntity<ReporteDevolucionesResponse> obtenerDevoluciones(
            @RequestParam @Min(2020) @Max(2100) int anio,
            @RequestParam @Min(1) @Max(12) int mes
    ) {
        return ResponseEntity.ok(reporteService.obtenerReporteDevoluciones(anio, mes));
    }

    @GetMapping("/reservas")
    public ResponseEntity<ReporteReservasResponse> obtenerReservas(
            @RequestParam @Min(2020) @Max(2100) int anio,
            @RequestParam @Min(1) @Max(12) int mes
    ) {
        return ResponseEntity.ok(reporteService.obtenerReporteReservas(anio, mes));
    }

    @GetMapping("/pagos")
    public ResponseEntity<ReportePagosResponse> obtenerPagos(
            @RequestParam @Min(2020) @Max(2100) int anio,
            @RequestParam @Min(1) @Max(12) int mes
    ) {
        return ResponseEntity.ok(reporteService.obtenerReportePagos(anio, mes));
    }

    @GetMapping("/paquetes")
    public ResponseEntity<ReportePaquetesResponse> obtenerPaquetes(
            @RequestParam @Min(2020) @Max(2100) int anio,
            @RequestParam @Min(1) @Max(12) int mes
    ) {
        return ResponseEntity.ok(reporteService.obtenerReportePaquetes(anio, mes));
    }

    @GetMapping("/destinos")
    public ResponseEntity<ReporteDestinosResponse> obtenerDestinos(
            @RequestParam @Min(2020) @Max(2100) int anio,
            @RequestParam @Min(1) @Max(12) int mes
    ) {
        return ResponseEntity.ok(reporteService.obtenerReporteDestinos(anio, mes));
    }

    @GetMapping("/{tipo}/exportar")
    public ResponseEntity<byte[]> exportarReporte(
            @PathVariable String tipo,
            @RequestParam @Min(2020) @Max(2100) int anio,
            @RequestParam @Min(1) @Max(12) int mes,
            @RequestParam(defaultValue = "XLSX") String formato
    ) {
        TipoReporte tipoEnum = parseTipo(tipo);
        FormatoReporte formatoEnum = parseFormato(formato);

        ArchivoReporteResponse archivo = reporteService.exportar(tipoEnum, anio, mes, formatoEnum);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(archivo.tipoMime()));
        headers.set(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"" + archivo.nombreArchivo() + "\"");
        headers.setCacheControl(CacheControl.noStore().getHeaderValue());
        headers.set("X-Content-Type-Options", "nosniff");

        return ResponseEntity.ok()
                .headers(headers)
                .body(archivo.contenido());
    }

    private TipoReporte parseTipo(String tipo) {
        if (tipo == null || tipo.isBlank()) {
            throw new SolicitudInvalidaException("Tipo de reporte inválido.");
        }
        try {
            return TipoReporte.valueOf(tipo.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new SolicitudInvalidaException("Tipo de reporte no soportado: " + tipo);
        }
    }

    private FormatoReporte parseFormato(String formato) {
        if (formato == null || formato.isBlank()) {
            return FormatoReporte.XLSX;
        }
        try {
            return FormatoReporte.valueOf(formato.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new SolicitudInvalidaException("Formato de exportación no soportado: " + formato);
        }
    }
}