package com.visiontour.dashboard.service;

import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.dashboard.dto.EgresosDevolucionesResponse;
import com.visiontour.dashboard.dto.IngresosConfirmadosResponse;
import com.visiontour.dashboard.repository.DashboardFinancieroRepository;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DashboardFinancieroServiceTests {

    @Mock
    private DashboardFinancieroRepository repository;

    private DashboardFinancieroService service;

    private final LocalDateTime desde =
            LocalDateTime.of(2026, 12, 1, 0, 0);

    private final LocalDateTime hasta =
            LocalDateTime.of(2027, 1, 1, 0, 0);

    private final OffsetDateTime consultadoEn =
            OffsetDateTime.parse("2026-12-15T10:00:00-05:00");

    @BeforeEach
    void setUp() {

        Clock clock = Clock.fixed(
                Instant.parse("2026-12-15T15:00:00Z"),
                ZoneId.of("America/Lima")
        );

        service = new DashboardFinancieroService(repository, clock);
    }

    @Test
    void debeObtenerIngresosConfirmadosDelMes() {

        when(repository.sumarIngresosAprobados(desde, hasta))
                .thenReturn(new BigDecimal("3200.00"));

        IngresosConfirmadosResponse resultado =
                service.obtenerIngresosConfirmados(2026, 12);

        assertThat(resultado.anio()).isEqualTo(2026);
        assertThat(resultado.mes()).isEqualTo(12);
        assertThat(resultado.moneda()).isEqualTo("PEN");
        assertThat(resultado.total()).isEqualTo(new BigDecimal("3200.00"));
        assertThat(resultado.consultadoEn()).isEqualTo(consultadoEn);

        verify(repository).contarPagosAprobadosConConfirmacionInconsistente();
        verify(repository).sumarIngresosAprobados(desde, hasta);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void debeObtenerEgresosDevolucionesDelMes() {

        when(repository.sumarDevolucionesRealizadas(desde, hasta))
                .thenReturn(new BigDecimal("560.00"));

        EgresosDevolucionesResponse resultado =
                service.obtenerEgresosDevoluciones(2026, 12);

        assertThat(resultado.anio()).isEqualTo(2026);
        assertThat(resultado.mes()).isEqualTo(12);
        assertThat(resultado.moneda()).isEqualTo("PEN");
        assertThat(resultado.total()).isEqualTo(new BigDecimal("560.00"));
        assertThat(resultado.consultadoEn()).isEqualTo(consultadoEn);

        verify(repository).sumarDevolucionesRealizadas(desde, hasta);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void debeRetornarCeroConDosDecimalesSinMovimientos() {

        when(repository.sumarIngresosAprobados(desde, hasta))
                .thenReturn(BigDecimal.ZERO);

        when(repository.sumarDevolucionesRealizadas(desde, hasta))
                .thenReturn(BigDecimal.ZERO);

        assertThat(service.obtenerIngresosConfirmados(2026, 12).total())
                .isEqualTo(new BigDecimal("0.00"));

        assertThat(service.obtenerEgresosDevoluciones(2026, 12).total())
                .isEqualTo(new BigDecimal("0.00"));
    }

    @Test
    void debeConstruirPeriodoDeFebreroBisiesto() {

        LocalDateTime inicioFebrero =
                LocalDateTime.of(2028, 2, 1, 0, 0);

        LocalDateTime inicioMarzo =
                LocalDateTime.of(2028, 3, 1, 0, 0);

        when(repository.sumarDevolucionesRealizadas(
                inicioFebrero, inicioMarzo))
                .thenReturn(new BigDecimal("150.00"));

        assertThat(service.obtenerEgresosDevoluciones(2028, 2).total())
                .isEqualByComparingTo("150.00");

        verify(repository).sumarDevolucionesRealizadas(
                inicioFebrero, inicioMarzo);
    }

    @ParameterizedTest
    @CsvSource({
            "2019, 12",
            "2101, 1",
            "2026, 0",
            "2026, 13"
    })
    void debeRechazarPeriodosInvalidos(int anio, int mes) {

        assertThatThrownBy(() ->
                service.obtenerIngresosConfirmados(anio, mes))
                .isInstanceOf(SolicitudInvalidaException.class);

        assertThatThrownBy(() ->
                service.obtenerEgresosDevoluciones(anio, mes))
                .isInstanceOf(SolicitudInvalidaException.class);

        verifyNoInteractions(repository);
    }

    @Test
    void debeRechazarIngresosCuandoExistenConfirmacionesInconsistentes() {

        when(repository.contarPagosAprobadosConConfirmacionInconsistente())
                .thenReturn(1L);

        assertThatThrownBy(() ->
                service.obtenerIngresosConfirmados(2026, 12))
                .isInstanceOf(IllegalStateException.class);

        verify(repository, never())
                .sumarIngresosAprobados(any(), any());
    }

    @Test
    void noDebeConvertirUnErrorDeConsultaEnCero() {

        when(repository.sumarDevolucionesRealizadas(desde, hasta))
                .thenThrow(new IllegalStateException("Error de consulta"));

        assertThatThrownBy(() ->
                service.obtenerEgresosDevoluciones(2026, 12))
                .isInstanceOf(IllegalStateException.class);
    }
}