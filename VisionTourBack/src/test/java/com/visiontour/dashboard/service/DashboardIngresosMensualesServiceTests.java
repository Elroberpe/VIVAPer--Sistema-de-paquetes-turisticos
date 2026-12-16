package com.visiontour.dashboard.service;

import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.dashboard.dto.IngresoMesResponse;
import com.visiontour.dashboard.dto.IngresosPorMesResponse;
import com.visiontour.dashboard.repository.DashboardIngresosMensualesRepository;
import com.visiontour.dashboard.repository.DashboardIngresosMensualesRepository.IngresoMesProyeccion;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardIngresosMensualesServiceTests {

    @Mock
    private DashboardIngresosMensualesRepository repository;

    private DashboardIngresosMensualesService service;

    // Reloj fijo al 15 de abril de 2026 a las 10:00 en Lima (-05:00).
    private final OffsetDateTime consultadoEn =
            OffsetDateTime.parse("2026-04-15T10:00:00-05:00");

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(
                Instant.parse("2026-04-15T15:00:00Z"),
                ZoneId.of("America/Lima")
        );

        service = new DashboardIngresosMensualesService(repository, clock);
    }

    @Test
    void debeRetornarDoceMesesNumericosParaAnioPasado() {
        LocalDateTime desde = LocalDateTime.of(2025, 1, 1, 0, 0);
        LocalDateTime hasta = LocalDateTime.of(2026, 1, 1, 0, 0);

        when(repository.sumarIngresosPorMes(desde, hasta)).thenReturn(List.of(
                proyeccion(1, new BigDecimal("1200.5")),
                proyeccion(12, new BigDecimal("3500.00"))
        ));

        IngresosPorMesResponse resultado = service.obtenerIngresosPorMes(2025);

        assertThat(resultado.anio()).isEqualTo(2025);
        assertThat(resultado.moneda()).isEqualTo("PEN");
        assertThat(resultado.consultadoEn()).isEqualTo(consultadoEn);
        assertThat(resultado.meses()).hasSize(12);
        assertThat(resultado.meses().get(0))
                .isEqualTo(new IngresoMesResponse(1, new BigDecimal("1200.50")));
        assertThat(resultado.meses().get(1))
                .isEqualTo(new IngresoMesResponse(2, new BigDecimal("0.00")));
        assertThat(resultado.meses().get(11))
                .isEqualTo(new IngresoMesResponse(12, new BigDecimal("3500.00")));
        assertThat(resultado.meses())
                .extracting(IngresoMesResponse::total)
                .doesNotContainNull();

        verify(repository).contarPagosAprobadosConConfirmacionInconsistente();
        verify(repository).sumarIngresosPorMes(desde, hasta);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void debeRetornarNullEnMesesFuturosParaAnioActual() {
        LocalDateTime desde = LocalDateTime.of(2026, 1, 1, 0, 0);
        LocalDateTime hasta = LocalDateTime.of(2027, 1, 1, 0, 0);

        when(repository.sumarIngresosPorMes(desde, hasta)).thenReturn(List.of(
                proyeccion(2, new BigDecimal("850.00")),
                proyeccion(4, new BigDecimal("400.00"))
        ));

        IngresosPorMesResponse resultado = service.obtenerIngresosPorMes(2026);

        assertThat(resultado.anio()).isEqualTo(2026);
        assertThat(resultado.moneda()).isEqualTo("PEN");
        assertThat(resultado.consultadoEn()).isEqualTo(consultadoEn);
        assertThat(resultado.meses()).hasSize(12);

        // Meses 1 a 4 (pasados y actual) deben ser numéricos.
        assertThat(resultado.meses().get(0))
                .isEqualTo(new IngresoMesResponse(1, new BigDecimal("0.00")));
        assertThat(resultado.meses().get(1))
                .isEqualTo(new IngresoMesResponse(2, new BigDecimal("850.00")));
        assertThat(resultado.meses().get(2))
                .isEqualTo(new IngresoMesResponse(3, new BigDecimal("0.00")));
        assertThat(resultado.meses().get(3))
                .isEqualTo(new IngresoMesResponse(4, new BigDecimal("400.00")));

        // Meses 5 a 12 (futuros) deben venir en null.
        for (int i = 4; i < 12; i++) {
            assertThat(resultado.meses().get(i))
                    .isEqualTo(new IngresoMesResponse(i + 1, null));
        }
    }

    @Test
    void debeRetornarTodosLosMesesEnNullParaAnioFuturoValido() {
        IngresosPorMesResponse resultado = service.obtenerIngresosPorMes(2027);

        assertThat(resultado.anio()).isEqualTo(2027);
        assertThat(resultado.moneda()).isEqualTo("PEN");
        assertThat(resultado.consultadoEn()).isEqualTo(consultadoEn);
        assertThat(resultado.meses()).hasSize(12);

        for (int i = 0; i < 12; i++) {
            assertThat(resultado.meses().get(i))
                    .isEqualTo(new IngresoMesResponse(i + 1, null));
        }

        verify(repository).contarPagosAprobadosConConfirmacionInconsistente();
        verify(repository, never()).sumarIngresosPorMes(any(), any());
    }

    @ParameterizedTest
    @ValueSource(ints = {2019, 2101, 0, -2026})
    void debeRechazarAniosFueraDeRango(int anioInvalido) {
        assertThatThrownBy(() -> service.obtenerIngresosPorMes(anioInvalido))
                .isInstanceOf(SolicitudInvalidaException.class);

        verifyNoInteractions(repository);
    }

    @Test
    void debeRechazarConsultaCuandoExistenConfirmacionesInconsistentes() {
        when(repository.contarPagosAprobadosConConfirmacionInconsistente())
                .thenReturn(1L);

        assertThatThrownBy(() -> service.obtenerIngresosPorMes(2026))
                .isInstanceOf(IllegalStateException.class);

        verify(repository, never()).sumarIngresosPorMes(any(), any());
    }

    @Test
    void noDebeConvertirUnErrorDeConsultaEnCero() {
        LocalDateTime desde = LocalDateTime.of(2026, 1, 1, 0, 0);
        LocalDateTime hasta = LocalDateTime.of(2027, 1, 1, 0, 0);

        when(repository.sumarIngresosPorMes(desde, hasta))
                .thenThrow(new IllegalStateException("Error de consulta"));

        assertThatThrownBy(() -> service.obtenerIngresosPorMes(2026))
                .isInstanceOf(IllegalStateException.class);
    }

    private IngresoMesProyeccion proyeccion(int mes, BigDecimal total) {
        return new IngresoMesProyeccion() {
            @Override
            public int getMes() {
                return mes;
            }

            @Override
            public BigDecimal getTotal() {
                return total;
            }
        };
    }
}
