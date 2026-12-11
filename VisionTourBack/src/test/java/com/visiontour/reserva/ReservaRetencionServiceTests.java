package com.visiontour.reserva;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.pago.enums.MetodoPago;
import com.visiontour.reserva.dto.ReservaDetalleResponse;
import com.visiontour.reserva.dto.RetenerReservaRequest;
import com.visiontour.reserva.entity.Reserva;
import com.visiontour.reserva.enums.EstadoReserva;
import com.visiontour.reserva.service.ReservaConsultaService;
import com.visiontour.reserva.service.ReservaRetencionService;
import com.visiontour.reserva.service.ReservaService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReservaRetencionServiceTests {

    private static final ZoneId ZONA_LIMA = ZoneId.of("America/Lima");

    @Mock
    private ReservaService reservaService;
    @Mock
    private ReservaConsultaService reservaConsultaService;

    private Clock clock;
    private ReservaRetencionService service;

    @BeforeEach
    void setUp() {
        clock = Clock.fixed(
                LocalDateTime.of(2026, 12, 26, 11, 30, 0).atZone(ZONA_LIMA).toInstant(),
                ZONA_LIMA);
        service = new ReservaRetencionService(reservaService, reservaConsultaService, clock);
    }

    @Test
    void retenerBloqueaRetieneYConstruyeDetalleEnMismaTransaccion() {
        Reserva reserva = new Reserva();
        reserva.setId(51L);
        LocalDateTime ahora = LocalDateTime.of(2026, 12, 26, 11, 30, 0);
        ReservaDetalleResponse esperado = new ReservaDetalleResponse(
                51L, "Machu Picchu", "Maravilla del mundo", "/api/paquetes/1/imagen", "Cusco", "Cusco, Perú",
                3, 2, LocalDate.of(2026, 12, 28), LocalDate.of(2026, 12, 30), 2, new BigDecimal("800.00"),
                EstadoReserva.PENDIENTE, EstadoPago.EN_REVISION, LocalDateTime.of(2026, 12, 25, 9, 0),
                true, 10L, new BigDecimal("400.00"), MetodoPago.YAPE, 1, LocalDateTime.of(2026, 12, 25, 9, 0),
                null, false, null, false, null, List.of(), List.of(), null, null);

        when(reservaService.bloquearParaOperacion(51L)).thenReturn(reserva);
        when(reservaConsultaService.construirDetalle(reserva, 3L, true, ahora)).thenReturn(esperado);

        ReservaDetalleResponse resultado = service.retener(51L, 3L, new RetenerReservaRequest("  Posible abono  "));

        assertThat(resultado).isSameAs(esperado);
        InOrder orden = inOrder(reservaService, reservaConsultaService);
        orden.verify(reservaService).bloquearParaOperacion(51L);
        orden.verify(reservaService).retenerReserva(reserva, 3L, "Posible abono", ahora);
        orden.verify(reservaConsultaService).construirDetalle(reserva, 3L, true, ahora);
    }

    @Test
    void retenerRechazaMotivoVacioSinBloquear() {
        assertThatThrownBy(() -> service.retener(51L, 3L, new RetenerReservaRequest("   ")))
                .isInstanceOf(SolicitudInvalidaException.class);
        verifyNoInteractions(reservaService, reservaConsultaService);
    }
}
