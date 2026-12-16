package com.visiontour.dashboard.service;

import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.dashboard.dto.ReservasMesResponse;
import com.visiontour.dashboard.dto.ReservasPendientesRevisionResponse;
import com.visiontour.dashboard.dto.ReservasPorMesResponse;
import com.visiontour.dashboard.repository.ReservasDashboardRepository;
import com.visiontour.dashboard.repository.ReservasDashboardRepository.ReservaMesProyeccion;
import com.visiontour.dashboard.repository.ReservasDashboardRepository.ReservaPendienteCandidataProyeccion;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReservasDashboardServiceTests {

    @Mock
    private ReservasDashboardRepository repository;

    private ReservasDashboardService service;

    // Reloj fijo al 15 de junio de 2026 a las 10:00 en Lima (-05:00).
    private final OffsetDateTime consultadoEn =
            OffsetDateTime.parse("2026-06-15T10:00:00-05:00");

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(
                Instant.parse("2026-06-15T15:00:00Z"),
                ZoneId.of("America/Lima")
        );
        service = new ReservasDashboardService(repository, clock);
    }

    @Test
    void debeRetornarDoceMesesNumericosParaAnioPasado() {
        LocalDateTime desde = LocalDateTime.of(2025, 1, 1, 0, 0);
        LocalDateTime hasta = LocalDateTime.of(2026, 1, 1, 0, 0);

        when(repository.contarReservasPorMes(desde, hasta)).thenReturn(List.of(
                mesProyeccion(1, 12),
                mesProyeccion(12, 5)
        ));

        ReservasPorMesResponse resultado = service.obtenerReservasPorMes(2025);

        assertThat(resultado.anio()).isEqualTo(2025);
        assertThat(resultado.consultadoEn()).isEqualTo(consultadoEn);
        assertThat(resultado.meses()).hasSize(12);
        assertThat(resultado.meses().get(0)).isEqualTo(new ReservasMesResponse(1, 12));
        assertThat(resultado.meses().get(1)).isEqualTo(new ReservasMesResponse(2, 0));
        assertThat(resultado.meses().get(11)).isEqualTo(new ReservasMesResponse(12, 5));
        assertThat(resultado.meses())
                .extracting(ReservasMesResponse::cantidadReservas)
                .doesNotContainNull();
    }

    @Test
    void debeRetornarNullEnMesesFuturosParaAnioActual() {
        LocalDateTime desde = LocalDateTime.of(2026, 1, 1, 0, 0);
        LocalDateTime hasta = LocalDateTime.of(2027, 1, 1, 0, 0);

        when(repository.contarReservasPorMes(desde, hasta)).thenReturn(List.of(
                mesProyeccion(1, 12),
                mesProyeccion(3, 18),
                mesProyeccion(6, 4)
        ));

        ReservasPorMesResponse resultado = service.obtenerReservasPorMes(2026);

        assertThat(resultado.meses().get(0)).isEqualTo(new ReservasMesResponse(1, 12));
        assertThat(resultado.meses().get(1)).isEqualTo(new ReservasMesResponse(2, 0));
        assertThat(resultado.meses().get(2)).isEqualTo(new ReservasMesResponse(3, 18));
        assertThat(resultado.meses().get(5)).isEqualTo(new ReservasMesResponse(6, 4));

        for (int i = 6; i < 12; i++) {
            assertThat(resultado.meses().get(i))
                    .isEqualTo(new ReservasMesResponse(i + 1, null));
        }
    }

    @Test
    void debeRetornarDoceMesesEnNullParaAnioFuturoSinConsultarRepositorio() {
        ReservasPorMesResponse resultado = service.obtenerReservasPorMes(2027);

        assertThat(resultado.anio()).isEqualTo(2027);
        assertThat(resultado.meses()).hasSize(12);
        assertThat(resultado.meses())
                .extracting(ReservasMesResponse::cantidadReservas)
                .containsOnlyNulls();
        verifyNoInteractions(repository);
    }

    @ParameterizedTest
    @ValueSource(ints = {2019, 2101})
    void debeRechazarAniosFueraDeRango(int anio) {
        assertThatThrownBy(() -> service.obtenerReservasPorMes(anio))
                .isInstanceOf(SolicitudInvalidaException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void debeAplicarReglasDeElegibilidadYPrecedenciaDePendientesRevision() {
        // Reloj en medianoche exacta del 2026-06-15 00:00:00 Lima.
        Clock clockMedianoche = Clock.fixed(
                Instant.parse("2026-06-15T05:00:00Z"),
                ZoneId.of("America/Lima")
        );
        service = new ReservasDashboardService(repository, clockMedianoche);

        // 1. Pendiente con pago EN_REVISION y salida futura -> COMPROBANTE
        var r1 = candidata(101L, "Ana Torres", "Machu Picchu",
                LocalDateTime.of(2026, 6, 10, 14, 30), LocalDate.of(2026, 7, 15),
                2, new BigDecimal("1600.0"), "PENDIENTE", "EN_REVISION",
                null, false);

        // 2. Pendiente con pago EN_REVISION y retención manual -> RESOLUCION_MANUAL (sin duplicar)
        var r2 = candidata(102L, "Carlos Ruiz", "Cusco",
                LocalDateTime.of(2026, 6, 11, 9, 0), LocalDate.of(2026, 7, 20),
                1, new BigDecimal("500.00"), "PENDIENTE", "EN_REVISION",
                null, true);

        // 3. Observada con pago RECHAZADO y retención manual -> RESOLUCION_MANUAL
        var r3 = candidata(103L, "Luis Mendoza", "Valle Sagrado",
                LocalDateTime.of(2026, 5, 28, 9, 15), LocalDate.of(2026, 6, 20),
                1, new BigDecimal("520.00"), "OBSERVADA", "RECHAZADO",
                LocalDateTime.of(2026, 6, 14, 9, 15), true);

        // 4. Observada esperando corrección vigente del cliente -> EXCLUIDA
        var r4 = candidata(104L, "Rosa Díaz", "Arequipa",
                LocalDateTime.of(2026, 6, 14, 12, 0), LocalDate.of(2026, 6, 25),
                2, new BigDecimal("900.00"), "OBSERVADA", "RECHAZADO",
                LocalDateTime.of(2026, 6, 15, 12, 0), false);

        // 5. Observada con plazo ordinario vencido justo ahora (00:00) antes de salida -> EXCLUIDA
        var r5 = candidata(105L, "Jorge Paz", "Puno",
                LocalDateTime.of(2026, 6, 13, 10, 0), LocalDate.of(2026, 6, 18),
                1, new BigDecimal("400.00"), "OBSERVADA", "RECHAZADO",
                LocalDateTime.of(2026, 6, 15, 0, 0), false);

        // 6. Observada sin vencimiento ordinario efectivo cuya salida inicia hoy (00:00) -> RESOLUCION_MANUAL
        var r6 = candidata(106L, "Elena Soto", "Ica",
                LocalDateTime.of(2026, 6, 14, 18, 0), LocalDate.of(2026, 6, 15),
                3, new BigDecimal("1200.00"), "OBSERVADA", "RECHAZADO",
                LocalDateTime.of(2026, 6, 15, 18, 0), false);

        when(repository.listarCandidatasPendientesRevision())
                .thenReturn(List.of(r1, r2, r3, r4, r5, r6));

        ReservasPendientesRevisionResponse resultado = service.obtenerReservasPendientesRevision();

        assertThat(resultado.total()).isEqualTo(4);
        assertThat(resultado.reservas()).hasSize(4);
        assertThat(resultado.reservas())
                .extracting(r -> r.id() + ":" + r.tipoRevision())
                .containsExactly(
                        "101:COMPROBANTE",
                        "102:RESOLUCION_MANUAL",
                        "103:RESOLUCION_MANUAL",
                        "106:RESOLUCION_MANUAL"
                );
        verify(repository).listarCandidatasPendientesRevision();
    }

    private ReservaMesProyeccion mesProyeccion(int mes, int cantidad) {
        return new ReservaMesProyeccion() {
            @Override
            public int getMes() {
                return mes;
            }

            @Override
            public int getCantidadReservas() {
                return cantidad;
            }
        };
    }

    private ReservaPendienteCandidataProyeccion candidata(
            Long id,
            String cliente,
            String paquete,
            LocalDateTime fechaReserva,
            LocalDate fechaSalida,
            int cantidadPersonas,
            BigDecimal importe,
            String estadoReserva,
            String estadoPago,
            LocalDateTime fechaVencimientoCorreccion,
            boolean requiereRevisionManual) {
        return new ReservaPendienteCandidataProyeccion() {
            @Override
            public Long getId() {
                return id;
            }

            @Override
            public String getCliente() {
                return cliente;
            }

            @Override
            public String getPaquete() {
                return paquete;
            }

            @Override
            public LocalDateTime getFechaReserva() {
                return fechaReserva;
            }

            @Override
            public LocalDate getFechaSalida() {
                return fechaSalida;
            }

            @Override
            public int getCantidadPersonas() {
                return cantidadPersonas;
            }

            @Override
            public BigDecimal getImporte() {
                return importe;
            }

            @Override
            public String getEstadoReserva() {
                return estadoReserva;
            }

            @Override
            public String getEstadoPago() {
                return estadoPago;
            }

            @Override
            public LocalDateTime getFechaVencimientoCorreccion() {
                return fechaVencimientoCorreccion;
            }

            @Override
            public boolean getRequiereRevisionManual() {
                return requiereRevisionManual;
            }
        };
    }
}