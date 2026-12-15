package com.visiontour.dashboard.service;

import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.dashboard.dto.EgresosDevolucionesResponse;
import com.visiontour.dashboard.dto.IngresosConfirmadosResponse;
import com.visiontour.dashboard.repository.DashboardFinancieroRepository;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.YearMonth;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(
        readOnly = true,
        isolation = Isolation.REPEATABLE_READ
)
public class DashboardFinancieroService {

    private static final String MONEDA = "PEN";

    private final DashboardFinancieroRepository repository;
    private final Clock clock;

    public DashboardFinancieroService(
            DashboardFinancieroRepository repository,
            @Qualifier("clock") Clock clock) {

        this.repository = repository;
        this.clock = clock;
    }

    public IngresosConfirmadosResponse obtenerIngresosConfirmados(
            int anio,
            int mes) {

        YearMonth periodo = validarPeriodo(anio, mes);

        OffsetDateTime consultadoEn = OffsetDateTime.now(clock);

        LocalDateTime desde = periodo.atDay(1).atStartOfDay();
        LocalDateTime hasta = desde.plusMonths(1);

        if (repository.contarPagosAprobadosConConfirmacionInconsistente() > 0) {
            throw new IllegalStateException(
                    "Existen pagos aprobados sin una confirmación única."
            );
        }

        BigDecimal total = repository
                .sumarIngresosAprobados(desde, hasta)
                .setScale(2);

        return new IngresosConfirmadosResponse(
                anio,
                mes,
                MONEDA,
                total,
                consultadoEn
        );
    }

    public EgresosDevolucionesResponse obtenerEgresosDevoluciones(
            int anio,
            int mes) {

        YearMonth periodo = validarPeriodo(anio, mes);

        OffsetDateTime consultadoEn = OffsetDateTime.now(clock);

        LocalDateTime desde = periodo.atDay(1).atStartOfDay();
        LocalDateTime hasta = desde.plusMonths(1);

        BigDecimal total = repository
                .sumarDevolucionesRealizadas(desde, hasta)
                .setScale(2);

        return new EgresosDevolucionesResponse(
                anio,
                mes,
                MONEDA,
                total,
                consultadoEn
        );
    }

    private YearMonth validarPeriodo(int anio, int mes) {

        if (anio < 2020 || anio > 2100 || mes < 1 || mes > 12) {
            throw new SolicitudInvalidaException(
                    "El año debe estar entre 2020 y 2100 y el mes entre 1 y 12."
            );
        }

        return YearMonth.of(anio, mes);
    }
}