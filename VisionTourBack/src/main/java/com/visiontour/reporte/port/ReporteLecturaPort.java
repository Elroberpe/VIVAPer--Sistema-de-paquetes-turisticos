package com.visiontour.reporte.port;

import com.visiontour.reporte.dto.FilaDestinoReporte;
import com.visiontour.reporte.dto.FilaDevolucionReporte;
import com.visiontour.reporte.dto.FilaIngresoReporte;
import com.visiontour.reporte.dto.FilaPagoReporte;
import com.visiontour.reporte.dto.FilaPaqueteReporte;
import com.visiontour.reporte.dto.FilaReservaReporte;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public interface ReporteLecturaPort {
    List<FilaIngresoReporte> listarIngresosAprobados(LocalDateTime inicio, LocalDateTime finExclusivo);
    BigDecimal sumarIngresosRetenidasConAbono(LocalDateTime inicio, LocalDateTime finExclusivo);
    BigDecimal sumarEgresosDevolucionesCompletadas(LocalDateTime inicio, LocalDateTime finExclusivo);
    List<FilaDevolucionReporte> listarDevoluciones(LocalDateTime inicio, LocalDateTime finExclusivo);
    List<FilaReservaReporte> listarReservas(LocalDateTime inicio, LocalDateTime finExclusivo);
    List<FilaPagoReporte> listarPagos(LocalDateTime inicio, LocalDateTime finExclusivo);
    List<FilaPaqueteReporte> listarResumenPaquetes(LocalDateTime inicio, LocalDateTime finExclusivo);
    List<FilaDestinoReporte> listarResumenDestinos(LocalDateTime inicio, LocalDateTime finExclusivo);
}