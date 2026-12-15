package com.visiontour.dashboard.service;

import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.dashboard.dto.PaquetesMasSolicitadosResponse;
import com.visiontour.dashboard.dto.RankingPaqueteResponse;
import com.visiontour.dashboard.repository.DashboardPaquetesRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class DashboardPaquetesService {

    private static final int LIMITE_PAQUETES = 5;

    private final DashboardPaquetesRepository repository;
    private final Clock clock;

    public DashboardPaquetesService(
            DashboardPaquetesRepository repository,
            @Qualifier("clock") Clock clock) {
        this.clock = clock;
        this.repository = repository;
    }

    public PaquetesMasSolicitadosResponse obtenerPaquetesMasSolicitados(
            int anio,
            int mes) {

        if (anio < 2020 || anio > 2100 || mes < 1 || mes > 12) {
            throw new SolicitudInvalidaException(
                    "El año debe estar entre 2020 y 2100 y el mes entre 1 y 12."
            );
        }

        LocalDateTime desde = YearMonth.of(anio, mes).atDay(1).atStartOfDay();
        LocalDateTime hasta = desde.plusMonths(1);

        List<RankingPaqueteResponse> resultados =
                repository.obtenerPaquetesMasSolicitados(desde, hasta, LIMITE_PAQUETES);

        return new PaquetesMasSolicitadosResponse(
                anio,
                mes,
                resultados,
                OffsetDateTime.now(clock)
        );
    }
}
