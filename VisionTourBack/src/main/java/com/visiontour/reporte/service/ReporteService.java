package com.visiontour.reporte.service;

import com.visiontour.reporte.dto.ArchivoReporteResponse;
import com.visiontour.reporte.dto.ReporteDestinosResponse;
import com.visiontour.reporte.dto.ReporteDevolucionesResponse;
import com.visiontour.reporte.dto.ReporteIngresosResponse;
import com.visiontour.reporte.dto.ReportePagosResponse;
import com.visiontour.reporte.dto.ReportePaquetesResponse;
import com.visiontour.reporte.dto.ReporteReservasResponse;
import com.visiontour.reporte.enums.FormatoReporte;
import com.visiontour.reporte.enums.TipoReporte;

public interface ReporteService {
    ReporteIngresosResponse obtenerReporteIngresos(int anio, int mes);
    ReporteDevolucionesResponse obtenerReporteDevoluciones(int anio, int mes);
    ReporteReservasResponse obtenerReporteReservas(int anio, int mes);
    ReportePagosResponse obtenerReportePagos(int anio, int mes);
    ReportePaquetesResponse obtenerReportePaquetes(int anio, int mes);
    ReporteDestinosResponse obtenerReporteDestinos(int anio, int mes);
    ArchivoReporteResponse exportar(TipoReporte tipo, int anio, int mes, FormatoReporte formato);
}