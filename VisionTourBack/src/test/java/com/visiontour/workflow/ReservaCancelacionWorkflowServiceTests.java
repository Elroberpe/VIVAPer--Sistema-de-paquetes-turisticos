package com.visiontour.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.visiontour.common.exception.ConflictoNegocioException;
import com.visiontour.pago.entity.Pago;
import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.pago.service.PagoService;
import com.visiontour.reserva.dto.CancelacionReservaResponse;
import com.visiontour.reserva.dto.CancelarReservaRequest;
import com.visiontour.reserva.dto.ResultadoCancelacion;
import com.visiontour.reserva.entity.Reserva;
import com.visiontour.reserva.enums.EstadoReserva;
import com.visiontour.reserva.enums.ResultadoCierre;
import com.visiontour.reserva.port.DevolucionAperturaPort;
import com.visiontour.reserva.service.ReservaService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Pruebas del coordinador transaccional ReservaCancelacionWorkflowService y su contrato DevolucionAperturaPort.
 */
@ExtendWith(MockitoExtension.class)
class ReservaCancelacionWorkflowServiceTests {

    private static final ZoneId ZONA_LIMA = ZoneId.of("America/Lima");
    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 12, 14, 10, 0, 0);

    @Mock
    private ReservaService reservaService;
    @Mock
    private PagoService pagoService;
    @Mock
    private DevolucionAperturaPort devolucionPort;

    private Clock clock;
    private ReservaCancelacionWorkflowService workflow;

    @BeforeEach
    void setUp() {
        clock = Clock.fixed(AHORA.atZone(ZONA_LIMA).toInstant(), ZONA_LIMA);
        workflow = new ReservaCancelacionWorkflowService(
                reservaService, pagoService, Optional.of(devolucionPort), clock);
    }

    @Test
    void cancelarConfirmadaConDevolucionRespetaOrdenDeBloqueosYConservaPagoAprobado() {
        Reserva reserva = new Reserva();
        reserva.setId(15L);
        reserva.setEstado(EstadoReserva.CANCELADA);
        Pago pago = new Pago();
        pago.setId(80L);
        pago.setEstado(EstadoPago.APROBADO);

        when(reservaService.bloquearParaOperacion(15L)).thenReturn(reserva);
        when(pagoService.bloquearPago(15L)).thenReturn(pago);
        when(reservaService.cancelarReserva(reserva, 99L, "Cliente canceló", null, AHORA))
                .thenReturn(new ResultadoCancelacion(
                        ResultadoCierre.CON_DEVOLUCION, true, 70, new BigDecimal("700.00"), false));

        CancelacionReservaResponse resp = workflow.cancelar(15L, 99L, new CancelarReservaRequest("Cliente canceló", null));

        assertThat(resp.reservaId()).isEqualTo(15L);
        assertThat(resp.estadoReserva()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(resp.estadoPago()).isEqualTo(EstadoPago.APROBADO);
        assertThat(resp.resultadoCierre()).isEqualTo(ResultadoCierre.CON_DEVOLUCION);
        assertThat(resp.requiereDevolucion()).isTrue();
        assertThat(resp.porcentajeAplicado()).isEqualTo(70);
        assertThat(resp.montoDevuelto()).isEqualByComparingTo("700.00");

        InOrder order = inOrder(reservaService, pagoService, devolucionPort);
        order.verify(reservaService).bloquearParaOperacion(15L);
        order.verify(pagoService).bloquearPago(15L);
        order.verify(devolucionPort).validarSinDevolucionPrevia(80L);
        order.verify(reservaService).cancelarReserva(reserva, 99L, "Cliente canceló", null, AHORA);
        order.verify(devolucionPort).crearPendiente(pago, new BigDecimal("700.00"), AHORA);

        verify(pagoService, never()).rechazarPagoPorCancelacionConDevolucion(any(), any(), any());
    }

    @Test
    void cancelarConfirmadaSinDevolucionNoInvocaCrearPendiente() {
        Reserva reserva = new Reserva();
        reserva.setId(17L);
        reserva.setEstado(EstadoReserva.CANCELADA);
        Pago pago = new Pago();
        pago.setId(82L);
        pago.setEstado(EstadoPago.APROBADO);

        when(reservaService.bloquearParaOperacion(17L)).thenReturn(reserva);
        when(pagoService.bloquearPago(17L)).thenReturn(pago);
        when(reservaService.cancelarReserva(reserva, 99L, "Aviso 1 día antes", null, AHORA))
                .thenReturn(new ResultadoCancelacion(ResultadoCierre.SIN_DEVOLUCION, false, 0, null, false));

        CancelacionReservaResponse resp = workflow.cancelar(17L, 99L, new CancelarReservaRequest("Aviso 1 día antes", null));

        assertThat(resp.resultadoCierre()).isEqualTo(ResultadoCierre.SIN_DEVOLUCION);
        assertThat(resp.requiereDevolucion()).isFalse();
        assertThat(resp.porcentajeAplicado()).isEqualTo(0);
        assertThat(resp.montoDevuelto()).isNull();
        verify(devolucionPort, never()).crearPendiente(any(), any(), any());
        verify(pagoService, never()).rechazarPagoPorCancelacionConDevolucion(any(), any(), any());
    }

    @Test
    void cancelarRetenidaConAbonoRechazaPagoEnRevisionYAbreDevolucion() {
        Reserva reserva = new Reserva();
        reserva.setId(18L);
        reserva.setEstado(EstadoReserva.CANCELADA);
        Pago pago = new Pago();
        pago.setId(83L);
        pago.setEstado(EstadoPago.RECHAZADO);

        when(reservaService.bloquearParaOperacion(18L)).thenReturn(reserva);
        when(pagoService.bloquearPago(18L)).thenReturn(pago);
        when(reservaService.cancelarReserva(reserva, 99L, "Abono parcial", new BigDecimal("400.00"), AHORA))
                .thenReturn(new ResultadoCancelacion(
                        ResultadoCierre.CON_DEVOLUCION, true, 100, new BigDecimal("400.00"), true));

        CancelacionReservaResponse resp = workflow.cancelar(
                18L, 99L, new CancelarReservaRequest("Abono parcial", new BigDecimal("400.00")));

        assertThat(resp.estadoPago()).isEqualTo(EstadoPago.RECHAZADO);
        assertThat(resp.montoDevuelto()).isEqualByComparingTo("400.00");
        verify(pagoService).rechazarPagoPorCancelacionConDevolucion(pago, 99L, AHORA);
        verify(devolucionPort).crearPendiente(pago, new BigDecimal("400.00"), AHORA);
    }

    @Test
    void siYaExisteDevolucionPreviaAbortaAntesDeCancelarReserva() {
        Reserva reserva = new Reserva();
        reserva.setId(19L);
        Pago pago = new Pago();
        pago.setId(84L);

        when(reservaService.bloquearParaOperacion(19L)).thenReturn(reserva);
        when(pagoService.bloquearPago(19L)).thenReturn(pago);
        doThrow(new ConflictoNegocioException("DEVOLUCION_YA_EXISTE", "Ya existe devolución."))
                .when(devolucionPort).validarSinDevolucionPrevia(84L);

        assertThatThrownBy(() -> workflow.cancelar(19L, 99L, new CancelarReservaRequest("Duplicado", null)))
                .isInstanceOf(ConflictoNegocioException.class)
                .extracting("codigo").isEqualTo("DEVOLUCION_YA_EXISTE");

        verify(reservaService, never()).cancelarReserva(any(), any(), any(), any(), any());
        verify(devolucionPort, never()).crearPendiente(any(), any(), any());
    }

    @Test
    void funcionaSinErroresCuandoModuloDevolucionesAunNoEstaConectado() {
        ReservaCancelacionWorkflowService sinPuerto = new ReservaCancelacionWorkflowService(
                reservaService, pagoService, Optional.empty(), clock);
        Reserva reserva = new Reserva();
        reserva.setId(20L);
        reserva.setEstado(EstadoReserva.CANCELADA);
        Pago pago = new Pago();
        pago.setId(85L);
        pago.setEstado(EstadoPago.APROBADO);

        when(reservaService.bloquearParaOperacion(20L)).thenReturn(reserva);
        when(pagoService.bloquearPago(20L)).thenReturn(pago);
        when(reservaService.cancelarReserva(eq(reserva), eq(99L), eq("Motivo"), eq(null), eq(AHORA)))
                .thenReturn(new ResultadoCancelacion(
                        ResultadoCierre.CON_DEVOLUCION, true, 100, new BigDecimal("800.00"), false));

        CancelacionReservaResponse resp = sinPuerto.cancelar(20L, 99L, new CancelarReservaRequest("Motivo", null));

        assertThat(resp.requiereDevolucion()).isTrue();
        assertThat(resp.montoDevuelto()).isEqualByComparingTo("800.00");
    }
}
