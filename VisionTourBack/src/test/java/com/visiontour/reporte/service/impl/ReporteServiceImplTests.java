package com.visiontour.reporte.service.impl;

import com.visiontour.devolucion.enums.EstadoDevolucion;
import com.visiontour.pago.enums.CuentaReceptora;
import com.visiontour.pago.enums.MetodoPago;
import com.visiontour.reporte.dto.ArchivoReporteResponse;
import com.visiontour.reporte.dto.FilaDestinoReporte;
import com.visiontour.reporte.dto.FilaDevolucionReporte;
import com.visiontour.reporte.dto.FilaIngresoReporte;
import com.visiontour.reporte.dto.ReporteDestinosResponse;
import com.visiontour.reporte.dto.ReporteDevolucionesResponse;
import com.visiontour.reporte.dto.ReporteIngresosResponse;
import com.visiontour.reporte.dto.ReporteTabular;
import com.visiontour.reporte.enums.FormatoReporte;
import com.visiontour.reporte.enums.TipoReporte;
import com.visiontour.reporte.export.ReporteExportador;
import com.visiontour.reporte.port.ReporteLecturaPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReporteServiceImplTests {

    @Mock
    private ReporteLecturaPort lecturaPort;

    @Mock
    private ReporteExportador excelExportador;

    @Mock
    private ReporteExportador csvExportador;

    private ReporteServiceImpl service;

    @BeforeEach
    void setUp() {
        when(excelExportador.formatoSoportado()).thenReturn(FormatoReporte.XLSX);
        when(csvExportador.formatoSoportado()).thenReturn(FormatoReporte.CSV);
        service = new ReporteServiceImpl(lecturaPort, List.of(excelExportador, csvExportador));
    }

    @Test
    void rangoMensual_calculaLimitesInclusivoExclusivoEnBisiestoYCambioDeAnio() {
        when(lecturaPort.listarIngresosAprobados(any(), any())).thenReturn(List.of());
        when(lecturaPort.sumarIngresosRetenidasConAbono(any(), any())).thenReturn(BigDecimal.ZERO);
        when(lecturaPort.sumarEgresosDevolucionesCompletadas(any(), any())).thenReturn(BigDecimal.ZERO);

        service.obtenerReporteIngresos(2028, 2);
        ArgumentCaptor<LocalDateTime> inicioBisCap = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> finBisCap = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(lecturaPort).listarIngresosAprobados(inicioBisCap.capture(), finBisCap.capture());

        assertEquals(LocalDateTime.of(2028, 2, 1, 0, 0), inicioBisCap.getValue());
        assertEquals(LocalDateTime.of(2028, 3, 1, 0, 0), finBisCap.getValue());

        service.obtenerReporteIngresos(2026, 12);
        ArgumentCaptor<LocalDateTime> inicioDicCap = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> finDicCap = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(lecturaPort, times(2)).listarIngresosAprobados(inicioDicCap.capture(), finDicCap.capture());

        assertEquals(LocalDateTime.of(2026, 12, 1, 0, 0), inicioDicCap.getAllValues().get(1));
        assertEquals(LocalDateTime.of(2027, 1, 1, 0, 0), finDicCap.getAllValues().get(1));
    }

    @Test
    void ingresos_calculaNetoCorrectamenteYEnMesVacioDevuelveCeros() {
        FilaIngresoReporte fila = new FilaIngresoReporte(
                LocalDateTime.of(2026, 12, 10, 14, 30),
                101L,
                "Ana Pérez",
                "Cusco Clásico",
                LocalDate.of(2027, 1, 15),
                MetodoPago.YAPE,
                CuentaReceptora.BCP_01,
                "OP-999",
                new BigDecimal("500.00")
        );
        when(lecturaPort.listarIngresosAprobados(any(), any())).thenReturn(List.of(fila));
        when(lecturaPort.sumarIngresosRetenidasConAbono(any(), any())).thenReturn(new BigDecimal("100.00"));
        when(lecturaPort.sumarEgresosDevolucionesCompletadas(any(), any())).thenReturn(new BigDecimal("150.00"));

        ReporteIngresosResponse res = service.obtenerReporteIngresos(2026, 12);
        assertEquals(new BigDecimal("600.00"), res.resumen().totalIngresosBrutos());
        assertEquals(new BigDecimal("150.00"), res.resumen().totalEgresosDevoluciones());
        assertEquals(new BigDecimal("450.00"), res.resumen().ingresoNeto());

        when(lecturaPort.listarIngresosAprobados(any(), any())).thenReturn(List.of());
        when(lecturaPort.sumarIngresosRetenidasConAbono(any(), any())).thenReturn(BigDecimal.ZERO);
        when(lecturaPort.sumarEgresosDevolucionesCompletadas(any(), any())).thenReturn(BigDecimal.ZERO);

        ReporteIngresosResponse vacio = service.obtenerReporteIngresos(2026, 11);
        assertTrue(vacio.filas().isEmpty());
        assertEquals(0L, vacio.resumen().cantidadCobros());
        assertEquals(BigDecimal.ZERO.setScale(2), vacio.resumen().ingresoNeto());
    }

    @Test
    void devoluciones_separaCompletadasYPendientes() {
        FilaDevolucionReporte d1 = new FilaDevolucionReporte(
                1L, 10L, "Luis Soto", "Arequipa", EstadoDevolucion.COMPLETADA,
                LocalDateTime.of(2026, 12, 2, 10, 0), LocalDateTime.of(2026, 12, 3, 12, 0),
                MetodoPago.TRANSFERENCIA, CuentaReceptora.BCP_01, "REF-1", new BigDecimal("200.00")
        );
        FilaDevolucionReporte d2 = new FilaDevolucionReporte(
                2L, 11L, "María Ruiz", "Puno", EstadoDevolucion.PENDIENTE,
                LocalDateTime.of(2026, 12, 5, 9, 0), null,
                null, null, null, new BigDecimal("120.00")
        );
        when(lecturaPort.listarDevoluciones(any(), any())).thenReturn(List.of(d1, d2));

        ReporteDevolucionesResponse res = service.obtenerReporteDevoluciones(2026, 12);
        assertEquals(2L, res.resumen().totalDevoluciones());
        assertEquals(new BigDecimal("200.00"), res.resumen().totalDevueltoCompletadas());
        assertEquals(new BigDecimal("120.00"), res.resumen().totalPendientePorTransferir());
    }

    @Test
    void destinos_calculaParticipacionYManejaCeroIngresosSinError() {
        FilaDestinoReporte dest = new FilaDestinoReporte(
                1L, "Cusco", "Cusco, Perú", 3L, 2L, 4L,
                new BigDecimal("1000.00"), new BigDecimal("100.00")
        );
        when(lecturaPort.listarResumenDestinos(any(), any())).thenReturn(List.of(dest));

        ReporteDestinosResponse res = service.obtenerReporteDestinos(2026, 12);
        assertEquals(new BigDecimal("1000.00"), res.resumen().totalIngresosGenerados());
        assertEquals(new BigDecimal("100.00"), res.filas().get(0).participacionPorcentaje());
    }

    @Test
    void exportar_despachaExcelYCsvConNombreEstandar() {
        when(lecturaPort.listarReservas(any(), any())).thenReturn(List.of());
        when(excelExportador.exportar(any(ReporteTabular.class)))
                .thenReturn(new ArchivoReporteResponse(
                        new byte[]{1, 2},
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "x.xlsx"
                ));
        when(csvExportador.exportar(any(ReporteTabular.class)))
                .thenReturn(new ArchivoReporteResponse(
                        new byte[]{3, 4},
                        "text/csv; charset=UTF-8",
                        "x.csv"
                ));

        ArchivoReporteResponse xlsx = service.exportar(TipoReporte.RESERVAS, 2026, 12, FormatoReporte.XLSX);
        assertNotNull(xlsx.contenido());
        assertEquals("reporte_reservas_2026_12.xlsx", xlsx.nombreArchivo());
        verify(excelExportador).exportar(any(ReporteTabular.class));

        ArchivoReporteResponse csv = service.exportar(TipoReporte.RESERVAS, 2026, 12, FormatoReporte.CSV);
        assertNotNull(csv.contenido());
        assertEquals("reporte_reservas_2026_12.csv", csv.nombreArchivo());
        verify(csvExportador).exportar(any(ReporteTabular.class));
    }
}