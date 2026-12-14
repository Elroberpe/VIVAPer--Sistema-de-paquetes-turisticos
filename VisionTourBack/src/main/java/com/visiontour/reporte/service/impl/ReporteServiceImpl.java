package com.visiontour.reporte.service.impl;

import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.devolucion.enums.EstadoDevolucion;
import com.visiontour.pago.enums.CuentaReceptora;
import com.visiontour.pago.enums.MetodoPago;
import com.visiontour.reporte.dto.ArchivoReporteResponse;
import com.visiontour.reporte.dto.FilaDestinoReporte;
import com.visiontour.reporte.dto.FilaDevolucionReporte;
import com.visiontour.reporte.dto.FilaIngresoReporte;
import com.visiontour.reporte.dto.FilaPagoReporte;
import com.visiontour.reporte.dto.FilaPaqueteReporte;
import com.visiontour.reporte.dto.FilaReservaReporte;
import com.visiontour.reporte.dto.PeriodoReporteResponse;
import com.visiontour.reporte.dto.ReporteDestinosResponse;
import com.visiontour.reporte.dto.ReporteDevolucionesResponse;
import com.visiontour.reporte.dto.ReporteIngresosResponse;
import com.visiontour.reporte.dto.ReportePagosResponse;
import com.visiontour.reporte.dto.ReportePaquetesResponse;
import com.visiontour.reporte.dto.ReporteReservasResponse;
import com.visiontour.reporte.dto.ReporteTabular;
import com.visiontour.reporte.dto.ResumenDestinosReporte;
import com.visiontour.reporte.dto.ResumenDevolucionesReporte;
import com.visiontour.reporte.dto.ResumenIngresosReporte;
import com.visiontour.reporte.dto.ResumenPagosReporte;
import com.visiontour.reporte.dto.ResumenPaquetesReporte;
import com.visiontour.reporte.dto.ResumenReservasReporte;
import com.visiontour.reporte.enums.FormatoReporte;
import com.visiontour.reporte.enums.TipoReporte;
import com.visiontour.reporte.export.ReporteExportador;
import com.visiontour.reporte.port.ReporteLecturaPort;
import com.visiontour.reporte.service.ReporteService;
import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.reserva.enums.EstadoReserva;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;



@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class ReporteServiceImpl implements ReporteService {

    private final ReporteLecturaPort lecturaPort;
    private final Map<FormatoReporte, ReporteExportador> exportadores;

    public ReporteServiceImpl(ReporteLecturaPort lecturaPort, List<ReporteExportador> listaExportadores) {
        this.lecturaPort = lecturaPort;
        this.exportadores = new EnumMap<>(FormatoReporte.class);
        if (listaExportadores != null) {
            for (ReporteExportador exp : listaExportadores) {
                if (exp != null && exp.formatoSoportado() != null) {
                    this.exportadores.put(exp.formatoSoportado(), exp);
                }
            }
        }
    }

    @Override
    public ReporteIngresosResponse obtenerReporteIngresos(int anio, int mes) {
        LocalDateTime[] rango = calcularRango(anio, mes);
        List<FilaIngresoReporte> filas = lecturaPort.listarIngresosAprobados(rango[0], rango[1]);
        BigDecimal abonosRetenidas = nz(lecturaPort.sumarIngresosRetenidasConAbono(rango[0], rango[1]));
        BigDecimal egresosDevoluciones = nz(lecturaPort.sumarEgresosDevolucionesCompletadas(rango[0], rango[1]));

        BigDecimal sumaCobros = filas.stream()
                .map(f -> nz(f.montoIngresado()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal ingresosBrutos = sumaCobros.add(abonosRetenidas).setScale(2, RoundingMode.HALF_UP);
        BigDecimal egresosScale = egresosDevoluciones.setScale(2, RoundingMode.HALF_UP);
        BigDecimal ingresoNeto = ingresosBrutos.subtract(egresosScale).setScale(2, RoundingMode.HALF_UP);

        // Cantidad real de cobros aprobados del mes (evita sumar +1 artificial por devoluciones).
        long cantidadCobros = filas.size();

        ResumenIngresosReporte resumen = new ResumenIngresosReporte(
                cantidadCobros,
                ingresosBrutos,
                egresosScale,
                ingresoNeto
        );
        return new ReporteIngresosResponse(new PeriodoReporteResponse(anio, mes), filas, resumen);
    }

    @Override
    public ReporteDevolucionesResponse obtenerReporteDevoluciones(int anio, int mes) {
        LocalDateTime[] rango = calcularRango(anio, mes);
        List<FilaDevolucionReporte> filas = lecturaPort.listarDevoluciones(rango[0], rango[1]);

        BigDecimal totalCompletadas = BigDecimal.ZERO;
        BigDecimal totalPendientes = BigDecimal.ZERO;

        for (FilaDevolucionReporte fila : filas) {
            BigDecimal monto = nz(fila.montoDevuelto());
            if (fila.estado() == EstadoDevolucion.COMPLETADA) {
                totalCompletadas = totalCompletadas.add(monto);
            } else if (fila.estado() == EstadoDevolucion.PENDIENTE) {
                totalPendientes = totalPendientes.add(monto);
            }
        }

        ResumenDevolucionesReporte resumen = new ResumenDevolucionesReporte(
                filas.size(),
                totalCompletadas.setScale(2, RoundingMode.HALF_UP),
                totalPendientes.setScale(2, RoundingMode.HALF_UP)
        );
        return new ReporteDevolucionesResponse(new PeriodoReporteResponse(anio, mes), filas, resumen);
    }

    @Override
    public ReporteReservasResponse obtenerReporteReservas(int anio, int mes) {
        LocalDateTime[] rango = calcularRango(anio, mes);
        List<FilaReservaReporte> filas = lecturaPort.listarReservas(rango[0], rango[1]);

        long totalViajeros = 0L;
        BigDecimal montoConfirmado = BigDecimal.ZERO;

        for (FilaReservaReporte fila : filas) {
            totalViajeros += Math.max(0, fila.cantidadPersonas());
            if (fila.estadoReserva() == EstadoReserva.CONFIRMADA) {
                montoConfirmado = montoConfirmado.add(nz(fila.precioTotal()));
            }
        }

        ResumenReservasReporte resumen = new ResumenReservasReporte(
                filas.size(),
                totalViajeros,
                montoConfirmado.setScale(2, RoundingMode.HALF_UP)
        );
        return new ReporteReservasResponse(new PeriodoReporteResponse(anio, mes), filas, resumen);
    }

    @Override
    public ReportePagosResponse obtenerReportePagos(int anio, int mes) {
        LocalDateTime[] rango = calcularRango(anio, mes);
        List<FilaPagoReporte> filas = lecturaPort.listarPagos(rango[0], rango[1]);

        long aprobados = 0L;
        long enRevision = 0L;
        long rechazados = 0L;

        for (FilaPagoReporte fila : filas) {
            if (fila.estadoPago() == EstadoPago.APROBADO) {
                aprobados++;
            } else if (fila.estadoPago() == EstadoPago.EN_REVISION) {
                enRevision++;
            } else if (fila.estadoPago() == EstadoPago.RECHAZADO) {
                rechazados++;
            }
        }

        ResumenPagosReporte resumen = new ResumenPagosReporte(
                filas.size(),
                aprobados,
                enRevision,
                rechazados
        );
        return new ReportePagosResponse(new PeriodoReporteResponse(anio, mes), filas, resumen);
    }

    @Override
    public ReportePaquetesResponse obtenerReportePaquetes(int anio, int mes) {
        LocalDateTime[] rango = calcularRango(anio, mes);
        List<FilaPaqueteReporte> filas = lecturaPort.listarResumenPaquetes(rango[0], rango[1]);

        long totalViajeros = 0L;
        BigDecimal totalIngresos = BigDecimal.ZERO;

        for (FilaPaqueteReporte fila : filas) {
            totalViajeros += Math.max(0L, fila.viajerosConfirmados());
            totalIngresos = totalIngresos.add(nz(fila.ingresosGenerados()));
        }

        ResumenPaquetesReporte resumen = new ResumenPaquetesReporte(
                filas.size(),
                totalViajeros,
                totalIngresos.setScale(2, RoundingMode.HALF_UP)
        );
        return new ReportePaquetesResponse(new PeriodoReporteResponse(anio, mes), filas, resumen);
    }

    @Override
    public ReporteDestinosResponse obtenerReporteDestinos(int anio, int mes) {
        LocalDateTime[] rango = calcularRango(anio, mes);
        List<FilaDestinoReporte> filas = lecturaPort.listarResumenDestinos(rango[0], rango[1]);

        long totalViajeros = 0L;
        BigDecimal totalIngresos = BigDecimal.ZERO;

        for (FilaDestinoReporte fila : filas) {
            totalViajeros += Math.max(0L, fila.viajerosConfirmados());
            totalIngresos = totalIngresos.add(nz(fila.ingresosGenerados()));
        }

        ResumenDestinosReporte resumen = new ResumenDestinosReporte(
                filas.size(),
                totalViajeros,
                totalIngresos.setScale(2, RoundingMode.HALF_UP)
        );
        return new ReporteDestinosResponse(new PeriodoReporteResponse(anio, mes), filas, resumen);
    }

    @Override
    public ArchivoReporteResponse exportar(TipoReporte tipo, int anio, int mes, FormatoReporte formato) {
        FormatoReporte formatoFinal = formato == null ? FormatoReporte.XLSX : formato;
        ReporteExportador exportador = exportadores.get(formatoFinal);
        if (exportador == null) {
            throw new SolicitudInvalidaException("Formato de exportación no soportado: " + formatoFinal);
        }

        ReporteTabular tabular = construirTabular(tipo, anio, mes);
        ArchivoReporteResponse archivo = exportador.exportar(tabular);
        String extension = formatoFinal == FormatoReporte.XLSX ? ".xlsx" : ".csv";
        String nombreEstandar = String.format(
                Locale.ROOT,
                "reporte_%s_%04d_%02d%s",
                tipo.name().toLowerCase(Locale.ROOT),
                anio,
                mes,
                extension
        );
        return new ArchivoReporteResponse(archivo.contenido(), archivo.tipoMime(), nombreEstandar);
    }

    private ReporteTabular construirTabular(TipoReporte tipo, int anio, int mes) {
        String nombreHoja = String.format(Locale.ROOT, "reporte_%s_%04d_%02d",
                tipo.name().toLowerCase(Locale.ROOT), anio, mes);
        String subtitulo = String.format(Locale.ROOT, "Periodo: %02d/%04d", mes, anio);

        return switch (tipo) {
            case INGRESOS -> {
                ReporteIngresosResponse rep = obtenerReporteIngresos(anio, mes);
                List<List<Object>> rows = new ArrayList<>();
                for (FilaIngresoReporte f : rep.filas()) {
                    rows.add(List.of(
                            nvl(f.fechaAprobacion()),
                            nvl(f.reservaId()),
                            nvl(f.cliente()),
                            nvl(f.paquete()),
                            nvl(f.fechaSalida()),
                            nvl(f.metodoPago()),
                            nvl(f.cuentaReceptora()),
                            nvl(f.referenciaOperacion()),
                            nz(f.montoIngresado())
                    ));
                }
                List<Object> totales = List.of(
                        "TOTAL NETO", "", "", "", "", "", "", "", nz(rep.resumen().ingresoNeto())
                );
                yield new ReporteTabular(
                        nombreHoja,
                        "Reporte Mensual de Ingresos",
                        subtitulo,
                        List.of("Fecha Aprobación", "Reserva ID", "Cliente", "Paquete",
                                "Fecha Salida", "Método Pago", "Cuenta Receptora",
                                "Referencia", "Monto Ingresado"),
                        rows,
                        totales
                );
            }
            case DEVOLUCIONES -> {
                ReporteDevolucionesResponse rep = obtenerReporteDevoluciones(anio, mes);
                List<List<Object>> rows = new ArrayList<>();
                for (FilaDevolucionReporte f : rep.filas()) {
                    rows.add(List.of(
                            nvl(f.devolucionId()),
                            nvl(f.reservaId()),
                            nvl(f.cliente()),
                            nvl(f.paquete()),
                            nvl(f.estado()),
                            nvl(f.fechaSolicitud()),
                            nvl(f.fechaDevolucion()),
                            nvl(f.metodoDevolucion()),
                            nvl(f.cuentaOrigen()),
                            nvl(f.referenciaOperacion()),
                            nz(f.montoDevuelto())
                    ));
                }
                BigDecimal sumaTotal = nz(rep.resumen().totalDevueltoCompletadas())
                        .add(nz(rep.resumen().totalPendientePorTransferir()));
                List<Object> totales = List.of(
                        "TOTAL", "", "", "", "", "", "", "", "", "", sumaTotal
                );
                yield new ReporteTabular(
                        nombreHoja,
                        "Reporte Mensual de Devoluciones",
                        subtitulo,
                        List.of("Devolución ID", "Reserva ID", "Cliente", "Paquete", "Estado",
                                "Fecha Solicitud", "Fecha Devolución", "Método",
                                "Cuenta Origen", "Referencia", "Monto Devuelto"),
                        rows,
                        totales
                );
            }
            case RESERVAS -> {
                ReporteReservasResponse rep = obtenerReporteReservas(anio, mes);
                List<List<Object>> rows = new ArrayList<>();
                for (FilaReservaReporte f : rep.filas()) {
                    rows.add(List.of(
                            nvl(f.reservaId()),
                            nvl(f.fechaReserva()),
                            nvl(f.cliente()),
                            nvl(f.paquete()),
                            nvl(f.destino()),
                            nvl(f.fechaSalida()),
                            f.cantidadPersonas(),
                            nz(f.precioTotal()),
                            nvl(f.estadoReserva()),
                            nvl(f.estadoPago())
                    ));
                }
                List<Object> totales = List.of(
                        "TOTAL", "", "", "", "", "",
                        rep.resumen().totalViajeros(),
                        nz(rep.resumen().montoConfirmado()),
                        "", ""
                );
                yield new ReporteTabular(
                        nombreHoja,
                        "Reporte Mensual de Reservas",
                        subtitulo,
                        List.of("Reserva ID", "Fecha Reserva", "Cliente", "Paquete", "Destino",
                                "Fecha Salida", "Personas", "Precio Total",
                                "Estado Reserva", "Estado Pago"),
                        rows,
                        totales
                );
            }
            case PAGOS -> {
                ReportePagosResponse rep = obtenerReportePagos(anio, mes);
                List<List<Object>> rows = new ArrayList<>();
                for (FilaPagoReporte f : rep.filas()) {
                    rows.add(List.of(
                            nvl(f.pagoId()),
                            nvl(f.reservaId()),
                            nvl(f.cliente()),
                            nvl(f.paquete()),
                            nz(f.montoReserva()),
                            nvl(f.metodoPago()),
                            f.numeroVersion(),
                            nvl(f.estadoPago()),
                            nvl(f.fechaEnvio()),
                            nvl(f.fechaRevision()),
                            nvl(f.cuentaReceptora()),
                            nvl(f.referenciaOperacion()),
                            nvl(f.motivoRechazo())
                    ));
                }
                List<Object> totales = List.of(
                        "TOTAL PAGOS", rep.resumen().totalPagos(), "", "", "",
                        "", "", "", "", "", "", "", ""
                );
                yield new ReporteTabular(
                        nombreHoja,
                        "Reporte Mensual de Pagos",
                        subtitulo,
                        List.of("Pago ID", "Reserva ID", "Cliente", "Paquete", "Monto Reserva",
                                "Método Pago", "Versión", "Estado Pago", "Fecha Envío",
                                "Fecha Revisión", "Cuenta Receptora", "Referencia", "Motivo Rechazo"),
                        rows,
                        totales
                );
            }
            case PAQUETES -> {
                ReportePaquetesResponse rep = obtenerReportePaquetes(anio, mes);
                List<List<Object>> rows = new ArrayList<>();
                for (FilaPaqueteReporte f : rep.filas()) {
                    rows.add(List.of(
                            nvl(f.paqueteId()),
                            nvl(f.paquete()),
                            nvl(f.destino()),
                            nvl(f.estadoActual()),
                            nz(f.precioActual()),
                            f.reservasConfirmadas(),
                            f.viajerosConfirmados(),
                            f.canceladasOVencidas(),
                            nz(f.ingresosGenerados())
                    ));
                }
                List<Object> totales = List.of(
                        "TOTAL", "", "", "", "", "",
                        rep.resumen().totalViajerosConfirmados(),
                        "",
                        nz(rep.resumen().totalIngresosGenerados())
                );
                yield new ReporteTabular(
                        nombreHoja,
                        "Reporte Mensual de Paquetes",
                        subtitulo,
                        List.of("Paquete ID", "Paquete", "Destino", "Estado Actual", "Precio Actual",
                                "Reservas Confirmadas", "Viajeros Confirmados",
                                "Canceladas/Vencidas", "Ingresos Generados"),
                        rows,
                        totales
                );
            }
            case DESTINOS -> {
                ReporteDestinosResponse rep = obtenerReporteDestinos(anio, mes);
                List<List<Object>> rows = new ArrayList<>();
                for (FilaDestinoReporte f : rep.filas()) {
                    rows.add(List.of(
                            nvl(f.destinoId()),
                            nvl(f.destino()),
                            nvl(f.ubicacion()),
                            f.paquetesPublicados(),
                            f.reservasConfirmadas(),
                            f.viajerosConfirmados(),
                            nz(f.ingresosGenerados()),
                            nz(f.participacionPorcentaje()) + "%"
                    ));
                }
                List<Object> totales = List.of(
                        "TOTAL", "", "", "", "",
                        rep.resumen().totalViajerosConfirmados(),
                        nz(rep.resumen().totalIngresosGenerados()),
                        ""
                );
                yield new ReporteTabular(
                        nombreHoja,
                        "Reporte Mensual de Destinos",
                        subtitulo,
                        List.of("Destino ID", "Destino", "Ubicación", "Paquetes Publicados",
                                "Reservas Confirmadas", "Viajeros Confirmados",
                                "Ingresos Generados", "Participación (%)"),
                        rows,
                        totales
                );
            }
        };
    }

    private LocalDateTime[] calcularRango(int anio, int mes) {
        YearMonth ym = YearMonth.of(anio, mes);
        LocalDateTime inicio = ym.atDay(1).atStartOfDay();
        LocalDateTime finExclusivo = ym.plusMonths(1).atDay(1).atStartOfDay();
        return new LocalDateTime[]{inicio, finExclusivo};
    }

    private BigDecimal nz(BigDecimal val) {
        return val == null ? BigDecimal.ZERO : val;
    }

    private Object nvl(Object val) {
        return val == null ? "" : val;
    }
}