package com.visiontour.dashboard.service;

import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.dashboard.dto.IngresoMesResponse;
import com.visiontour.dashboard.dto.IngresosPorMesResponse;
import com.visiontour.dashboard.repository.DashboardIngresosMensualesRepository;
import com.visiontour.dashboard.repository.DashboardIngresosMensualesRepository.IngresoMesProyeccion;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Servicio de lectura para la serie anual de ingresos confirmados por mes (HU-DG07).
 */
@Service
@Transactional(
        readOnly = true,
        isolation = Isolation.REPEATABLE_READ
)
public class DashboardIngresosMensualesService {

    private static final String MONEDA = "PEN";
    private static final BigDecimal CERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private final DashboardIngresosMensualesRepository repository;
    private final Clock clock;

    public DashboardIngresosMensualesService(
            DashboardIngresosMensualesRepository repository,
            @Qualifier("clock") Clock clock) {

        this.repository = repository;
        this.clock = clock;
    }

    /**
     * Obtiene los ingresos confirmados de los 12 meses del año solicitado.
     * Los meses futuros respecto al reloj del sistema se devuelven con total null.
     */
    public IngresosPorMesResponse obtenerIngresosPorMes(int anio) {

        validarAnio(anio);

        // Capturamos la fecha de consulta una sola vez para mantener consistencia
        // al decidir qué meses son pasados/actuales y cuáles son futuros.
        OffsetDateTime consultadoEn = OffsetDateTime.now(clock);

        if (repository.contarPagosAprobadosConConfirmacionInconsistente() > 0) {
            throw new IllegalStateException(
                    "Existen pagos aprobados sin una confirmación única."
            );
        }

        int anioActual = consultadoEn.getYear();
        int mesActual = consultadoEn.getMonthValue();

        Map<Integer, BigDecimal> totalesPorMes = new HashMap<>();

        // Solo consultamos la base de datos si el año tiene al menos un mes transcurrido o en curso.
        if (anio <= anioActual) {
            LocalDateTime desde = LocalDateTime.of(anio, 1, 1, 0, 0);
            LocalDateTime hasta = desde.plusYears(1);

            for (IngresoMesProyeccion fila : repository.sumarIngresosPorMes(desde, hasta)) {
                BigDecimal monto = fila.getTotal() == null ? BigDecimal.ZERO : fila.getTotal();
                totalesPorMes.put(fila.getMes(), monto.setScale(2, RoundingMode.HALF_UP));
            }
        }

        List<IngresoMesResponse> meses = construirSerieAnual(
                anio, anioActual, mesActual, totalesPorMes);

        return new IngresosPorMesResponse(
                anio,
                MONEDA,
                meses,
                consultadoEn
        );
    }

    private List<IngresoMesResponse> construirSerieAnual(
            int anio,
            int anioActual,
            int mesActual,
            Map<Integer, BigDecimal> totalesPorMes) {

        List<IngresoMesResponse> meses = new ArrayList<>(12);

        for (int mes = 1; mes <= 12; mes++) {
            boolean esMesFuturo = anio > anioActual
                    || (anio == anioActual && mes > mesActual);

            BigDecimal total = esMesFuturo
                    ? null
                    : totalesPorMes.getOrDefault(mes, CERO);

            meses.add(new IngresoMesResponse(mes, total));
        }

        return List.copyOf(meses);
    }

    private void validarAnio(int anio) {

        if (anio < 2020 || anio > 2100) {
            throw new SolicitudInvalidaException(
                    "El año debe estar entre 2020 y 2100."
            );
        }
    }
}
