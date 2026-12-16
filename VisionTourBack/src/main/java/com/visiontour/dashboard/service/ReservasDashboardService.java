package com.visiontour.dashboard.service;

import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.dashboard.dto.ReservaPendienteDashboardResponse;
import com.visiontour.dashboard.dto.ReservasMesResponse;
import com.visiontour.dashboard.dto.ReservasPendientesRevisionResponse;
import com.visiontour.dashboard.dto.ReservasPorMesResponse;
import com.visiontour.dashboard.repository.ReservasDashboardRepository;
import com.visiontour.dashboard.repository.ReservasDashboardRepository.ReservaMesProyeccion;
import com.visiontour.dashboard.repository.ReservasDashboardRepository.ReservaPendienteCandidataProyeccion;
import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.reserva.enums.EstadoReserva;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class ReservasDashboardService {

    private static final ZoneId ZONA_LIMA = ZoneId.of("America/Lima");
    private static final String TIPO_RESOLUCION_MANUAL = "RESOLUCION_MANUAL";
    private static final String TIPO_COMPROBANTE = "COMPROBANTE";

    private final ReservasDashboardRepository repository;
    private final Clock clock;

    public ReservasDashboardService(
            ReservasDashboardRepository repository,
            @Qualifier("clock") Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public ReservasPorMesResponse obtenerReservasPorMes(int anio) {
        validarAnio(anio);

        OffsetDateTime consultadoEn = OffsetDateTime.now(clock);
        int anioActual = consultadoEn.getYear();
        int mesActual = consultadoEn.getMonthValue();

        Map<Integer, Integer> conteoPorMes = new HashMap<>();

        if (anio <= anioActual) {
            LocalDateTime desde = LocalDateTime.of(anio, 1, 1, 0, 0);
            LocalDateTime hasta = desde.plusYears(1);

            for (ReservaMesProyeccion fila : repository.contarReservasPorMes(desde, hasta)) {
                conteoPorMes.put(fila.getMes(), fila.getCantidadReservas());
            }
        }

        List<ReservasMesResponse> meses = construirSerieAnual(
                anio, anioActual, mesActual, conteoPorMes);

        return new ReservasPorMesResponse(anio, meses, consultadoEn);
    }

    public ReservasPendientesRevisionResponse obtenerReservasPendientesRevision() {
        OffsetDateTime consultadoEn = OffsetDateTime.now(clock);
        LocalDateTime ahora = consultadoEn.toLocalDateTime().truncatedTo(ChronoUnit.SECONDS);

        List<ReservaPendienteDashboardResponse> elegibles = new ArrayList<>();

        for (ReservaPendienteCandidataProyeccion candidata : repository.listarCandidatasPendientesRevision()) {
            EstadoReserva estadoReserva = EstadoReserva.valueOf(candidata.getEstadoReserva());
            if (estadoReserva != EstadoReserva.PENDIENTE && estadoReserva != EstadoReserva.OBSERVADA) {
                continue;
            }

            LocalDateTime limiteSalida = candidata.getFechaSalida().atStartOfDay();
            LocalDateTime plazoCorreccion = candidata.getFechaVencimientoCorreccion();
            boolean retencionAlmacenada = candidata.getRequiereRevisionManual();

            // Precedencia: observada con plazo ordinario vencido antes de la salida y sin retención manual.
            boolean vencidaOrdinaria = estadoReserva == EstadoReserva.OBSERVADA
                    && !retencionAlmacenada
                    && plazoCorreccion != null
                    && plazoCorreccion.isBefore(limiteSalida)
                    && !ahora.isBefore(plazoCorreccion);

            if (vencidaOrdinaria) {
                continue;
            }

            boolean revisionManualEfectiva = retencionAlmacenada || !ahora.isBefore(limiteSalida);
            EstadoPago estadoPago = EstadoPago.valueOf(candidata.getEstadoPago());
            boolean comprobanteEnRevision = estadoPago == EstadoPago.EN_REVISION;

            if (!revisionManualEfectiva && !comprobanteEnRevision) {
                continue;
            }

            String tipoRevision = revisionManualEfectiva
                    ? TIPO_RESOLUCION_MANUAL
                    : TIPO_COMPROBANTE;

            OffsetDateTime fechaReservaLima = candidata.getFechaReserva()
                    .atZone(ZONA_LIMA)
                    .toOffsetDateTime();

            elegibles.add(new ReservaPendienteDashboardResponse(
                    candidata.getId(),
                    candidata.getCliente(),
                    candidata.getPaquete(),
                    fechaReservaLima,
                    candidata.getFechaSalida(),
                    candidata.getCantidadPersonas(),
                    candidata.getImporte().setScale(2, RoundingMode.HALF_UP),
                    estadoReserva,
                    estadoPago,
                    tipoRevision
            ));
        }

        List<ReservaPendienteDashboardResponse> resultado = List.copyOf(elegibles);
        return new ReservasPendientesRevisionResponse(
                resultado.size(),
                resultado,
                consultadoEn
        );
    }

    private List<ReservasMesResponse> construirSerieAnual(
            int anio,
            int anioActual,
            int mesActual,
            Map<Integer, Integer> conteoPorMes) {

        List<ReservasMesResponse> meses = new ArrayList<>(12);

        for (int mes = 1; mes <= 12; mes++) {
            boolean esMesFuturo = anio > anioActual
                    || (anio == anioActual && mes > mesActual);

            Integer cantidad = esMesFuturo
                    ? null
                    : conteoPorMes.getOrDefault(mes, 0);

            meses.add(new ReservasMesResponse(mes, cantidad));
        }

        return List.copyOf(meses);
    }

    private void validarAnio(int anio) {
        if (anio < 2020 || anio > 2100) {
            throw new SolicitudInvalidaException("El año debe estar entre 2020 y 2100.");
        }
    }
}