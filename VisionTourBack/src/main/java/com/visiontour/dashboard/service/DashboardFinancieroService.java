package com.visiontour.dashboard.service;

import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.dashboard.dto.IndicadoresFinancierosResponse;
import com.visiontour.dashboard.repository.DashboardFinancieroRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class DashboardFinancieroService {

    private final DashboardFinancieroRepository repository;

    public DashboardFinancieroService(
            DashboardFinancieroRepository repository) {
        this.repository = repository;
    }

    public IndicadoresFinancierosResponse obtenerIndicadores(
            LocalDateTime desde,
            LocalDateTime hasta) {

        if (desde == null || hasta == null || !desde.isBefore(hasta)) {
            throw new SolicitudInvalidaException(
                    "El periodo de consulta no es válido."
            );
        }

        BigDecimal ingresosAprobados =
                repository.sumarIngresosAprobados(desde, hasta);

        BigDecimal ingresosRetenidos =
                repository.sumarIngresosRetenidos(desde, hasta);

        BigDecimal devolucionesRealizadas =
                repository.sumarDevolucionesRealizadas(desde, hasta);

        BigDecimal ingresosBrutos =
                ingresosAprobados.add(ingresosRetenidos);

        BigDecimal ingresosNetos =
                ingresosBrutos.subtract(devolucionesRealizadas);

        return new IndicadoresFinancierosResponse(
                ingresosAprobados,
                ingresosRetenidos,
                ingresosBrutos,
                devolucionesRealizadas,
                ingresosNetos
        );
    }
}