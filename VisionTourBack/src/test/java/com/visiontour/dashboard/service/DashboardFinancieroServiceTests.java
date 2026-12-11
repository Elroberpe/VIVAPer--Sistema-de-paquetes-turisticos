package com.visiontour.dashboard.service;

import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.dashboard.dto.IndicadoresFinancierosResponse;
import com.visiontour.dashboard.repository.DashboardFinancieroRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class DashboardFinancieroServiceTests {

    @Mock
    private DashboardFinancieroRepository repository;

    @InjectMocks
    private DashboardFinancieroService service;

    private final LocalDateTime desde =
            LocalDateTime.of(2026, 12, 1, 0, 0);

    private final LocalDateTime hasta =
            LocalDateTime.of(2027, 1, 1, 0, 0);

    @Test
    void debeCalcularIndicadoresFinancierosCorrectamente() {

        when(repository.sumarIngresosAprobados(desde, hasta))
                .thenReturn(new BigDecimal("4500.00"));

        when(repository.sumarIngresosRetenidos(desde, hasta))
                .thenReturn(new BigDecimal("500.00"));

        when(repository.sumarDevolucionesRealizadas(desde, hasta))
                .thenReturn(new BigDecimal("800.00"));

        IndicadoresFinancierosResponse resultado =
                service.obtenerIndicadores(desde, hasta);

        assertThat(resultado.ingresosAprobados())
                .isEqualByComparingTo("4500.00");

        assertThat(resultado.ingresosRetenidos())
                .isEqualByComparingTo("500.00");

        assertThat(resultado.ingresosBrutos())
                .isEqualByComparingTo("5000.00");

        assertThat(resultado.devolucionesRealizadas())
                .isEqualByComparingTo("800.00");

        assertThat(resultado.ingresosNetos())
                .isEqualByComparingTo("4200.00");
    }

    @Test
    void debeRetornarCeroCuandoNoExistenMovimientos() {

        when(repository.sumarIngresosAprobados(desde, hasta))
                .thenReturn(BigDecimal.ZERO);

        when(repository.sumarIngresosRetenidos(desde, hasta))
                .thenReturn(BigDecimal.ZERO);

        when(repository.sumarDevolucionesRealizadas(desde, hasta))
                .thenReturn(BigDecimal.ZERO);

        IndicadoresFinancierosResponse resultado =
                service.obtenerIndicadores(desde, hasta);

        assertThat(resultado.ingresosAprobados()).isZero();
        assertThat(resultado.ingresosRetenidos()).isZero();
        assertThat(resultado.ingresosBrutos()).isZero();
        assertThat(resultado.devolucionesRealizadas()).isZero();
        assertThat(resultado.ingresosNetos()).isZero();
    }

    @Test
    void debePermitirIngresosNetosNegativos() {

        when(repository.sumarIngresosAprobados(desde, hasta))
                .thenReturn(new BigDecimal("100.00"));

        when(repository.sumarIngresosRetenidos(desde, hasta))
                .thenReturn(BigDecimal.ZERO);

        when(repository.sumarDevolucionesRealizadas(desde, hasta))
                .thenReturn(new BigDecimal("300.00"));

        IndicadoresFinancierosResponse resultado =
                service.obtenerIndicadores(desde, hasta);

        assertThat(resultado.ingresosNetos())
                .isEqualByComparingTo("-200.00");
    }

    @Test
    void debeRechazarPeriodoInvertido() {

        assertThatThrownBy(() ->
                service.obtenerIndicadores(hasta, desde))
                .isInstanceOf(SolicitudInvalidaException.class);

        verifyNoInteractions(repository);
    }

    @Test
    void debeRechazarFechasIguales() {

        assertThatThrownBy(() ->
                service.obtenerIndicadores(desde, desde))
                .isInstanceOf(SolicitudInvalidaException.class);

        verifyNoInteractions(repository);
    }

    @Test
    void debeRechazarFechasNulas() {

        assertThatThrownBy(() ->
                service.obtenerIndicadores(null, hasta))
                .isInstanceOf(SolicitudInvalidaException.class);

        assertThatThrownBy(() ->
                service.obtenerIndicadores(desde, null))
                .isInstanceOf(SolicitudInvalidaException.class);

        verifyNoInteractions(repository);
    }
}