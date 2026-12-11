package com.visiontour.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.visiontour.common.exception.ConflictoNegocioException;
import com.visiontour.pago.dto.AprobarPagoRequest;
import com.visiontour.pago.dto.MovimientoVerificadoRequest;
import com.visiontour.pago.dto.ObservarPagoRequest;
import com.visiontour.pago.dto.PagoResumenResponse;
import com.visiontour.pago.dto.PagoRevisionResponse;
import com.visiontour.pago.dto.ResolverPagoRequest;
import com.visiontour.pago.entity.Pago;
import com.visiontour.pago.enums.CuentaReceptora;
import com.visiontour.pago.enums.DecisionResolucion;
import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.pago.enums.MetodoPago;
import com.visiontour.pago.service.PagoService;
import com.visiontour.reserva.dto.CrearReservaRequest;
import com.visiontour.reserva.dto.IndicadoresReserva;
import com.visiontour.reserva.dto.ReservaDetalleResponse;
import com.visiontour.reserva.entity.Reserva;
import com.visiontour.reserva.enums.EstadoReserva;
import com.visiontour.reserva.service.ReservaConsultaService;
import com.visiontour.reserva.service.ReservaService;
import com.visiontour.devolucion.dto.CompletarDevolucionRequest;
import com.visiontour.devolucion.dto.DevolucionAdminResponse;
import com.visiontour.devolucion.enums.EstadoDevolucion;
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
import org.springframework.web.multipart.MultipartFile;
import com.visiontour.devolucion.service.DevolucionService;

@ExtendWith(MockitoExtension.class)
class ReservaPagoWorkflowServiceTests {

    private static final ZoneId ZONA_LIMA = ZoneId.of("America/Lima");

    @Mock
    private ReservaService reservaService;
    @Mock
    private PagoService pagoService;
    @Mock
    private ReservaConsultaService reservaConsultaService;
    @Mock
    private DevolucionService devolucionService;

    private Clock clock;
    private LocalDateTime ahora;
    private ReservaPagoWorkflowService workflow;

    @BeforeEach
    void setUp() {
        ahora = LocalDateTime.of(2026, 12, 25, 9, 0, 0);
        clock = Clock.fixed(ahora.atZone(ZONA_LIMA).toInstant(), ZONA_LIMA);
        workflow = new ReservaPagoWorkflowService(
                reservaService,
                pagoService,
                reservaConsultaService,
                clock,
                devolucionService
        );
    }

    @Test
    void crearBloqueaAntesDeCapturarAhoraYRegistraReservaYPago() {
        CrearReservaRequest datos = new CrearReservaRequest(10L, 2, new BigDecimal("400.00"), MetodoPago.YAPE);
        MultipartFile comprobante = mock(MultipartFile.class);
        Reserva reserva = new Reserva();
        reserva.setId(51L);
        ReservaDetalleResponse detalleEsperado = new ReservaDetalleResponse(
                51L, "Machu Picchu", "Maravilla del mundo", "/api/paquetes/1/imagen", "Cusco", "Cusco, Perú",
                3, 2, LocalDate.of(2026, 12, 28), LocalDate.of(2026, 12, 30), 2, new BigDecimal("800.00"),
                EstadoReserva.PENDIENTE, EstadoPago.EN_REVISION, ahora, false, 10L,
                new BigDecimal("400.00"), MetodoPago.YAPE, 1, ahora, null, false, null, false, null,
                List.of(), List.of(), null, null);

        when(reservaService.crearPendiente(7L, 10L, 2, new BigDecimal("400.00"), ahora)).thenReturn(reserva);
        when(reservaConsultaService.construirDetalle(reserva, 7L, false, ahora)).thenReturn(detalleEsperado);

        ReservaDetalleResponse resultado = workflow.crear(7L, datos, comprobante);

        assertThat(resultado).isSameAs(detalleEsperado);
        InOrder orden = inOrder(reservaService, pagoService, reservaConsultaService);
        orden.verify(reservaService).bloquearSalidaParaCreacion(10L);
        orden.verify(reservaService).crearPendiente(7L, 10L, 2, new BigDecimal("400.00"), ahora);
        orden.verify(pagoService).registrarPagoInicial(51L, MetodoPago.YAPE, comprobante, ahora);
        orden.verify(reservaConsultaService).construirDetalle(reserva, 7L, false, ahora);
    }

    @Test
    void aprobarSigueOrdenDeBloqueoYConfirmaReserva() {
        Reserva reserva = new Reserva();
        reserva.setId(51L);
        reserva.setPrecioTotal(new BigDecimal("800.00"));
        reserva.setEstado(EstadoReserva.CONFIRMADA);
        Pago pago = new Pago();

        MovimientoVerificadoRequest mov = new MovimientoVerificadoRequest(
                CuentaReceptora.BCP_01, "009821", new BigDecimal("800.00"));
        AprobarPagoRequest datos = new AprobarPagoRequest(1, mov);
        PagoResumenResponse resumen = new PagoResumenResponse(
                100L, MetodoPago.YAPE, EstadoPago.APROBADO, ahora, 1, null);
        IndicadoresReserva indicadores = new IndicadoresReserva(null, false, false, false);

        when(reservaService.bloquearParaOperacion(51L)).thenReturn(reserva);
        when(pagoService.bloquearPago(51L)).thenReturn(pago);
        when(pagoService.obtenerResumen(51L)).thenReturn(resumen);
        when(reservaConsultaService.calcularIndicadores(reserva, resumen, 3L, true, ahora)).thenReturn(indicadores);

        PagoRevisionResponse respuesta = workflow.aprobar(51L, 3L, datos);

        assertThat(respuesta.estadoReserva()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(respuesta.estadoPago()).isEqualTo(EstadoPago.APROBADO);
        InOrder orden = inOrder(reservaService, pagoService);
        orden.verify(reservaService).bloquearParaOperacion(51L);
        orden.verify(pagoService).bloquearPago(51L);
        orden.verify(pagoService).aprobarPago(pago, 1, new BigDecimal("800.00"), mov, 3L, ahora);
        orden.verify(reservaService).confirmarReserva(reserva, 3L, false, null, ahora);
    }

    @Test
    void observarCoordinaPagoYReservaEnOrden() {
        Reserva reserva = new Reserva();
        reserva.setId(51L);
        reserva.setEstado(EstadoReserva.OBSERVADA);
        Pago pago = new Pago();
        ObservarPagoRequest datos = new ObservarPagoRequest("Captura incompleta", true, 1);
        PagoResumenResponse resumen = new PagoResumenResponse(
                100L, MetodoPago.YAPE, EstadoPago.RECHAZADO, ahora, 1, "Captura incompleta");
        IndicadoresReserva indicadores = new IndicadoresReserva(ahora.plusHours(24), false, true, false);

        when(reservaService.bloquearParaOperacion(51L)).thenReturn(reserva);
        when(pagoService.bloquearPago(51L)).thenReturn(pago);
        when(pagoService.obtenerResumen(51L)).thenReturn(resumen);
        when(reservaConsultaService.calcularIndicadores(reserva, resumen, 3L, true, ahora)).thenReturn(indicadores);

        PagoRevisionResponse respuesta = workflow.observar(51L, 3L, datos);

        assertThat(respuesta.requiereRevisionManual()).isTrue();
        InOrder orden = inOrder(reservaService, pagoService);
        orden.verify(reservaService).bloquearParaOperacion(51L);
        orden.verify(pagoService).bloquearPago(51L);
        orden.verify(pagoService).observarPago(pago, 1, "Captura incompleta", 3L, ahora);
        orden.verify(reservaService).observarReserva(reserva, 3L, true, "Captura incompleta", ahora);
    }

    @Test
    void reenviarValidaReservaAntesDeReemplazarArchivoEnPago() {
        Reserva reserva = new Reserva();
        reserva.setId(51L);
        Pago pago = new Pago();
        MultipartFile comprobante = mock(MultipartFile.class);

        when(reservaService.bloquearParaOperacion(51L)).thenReturn(reserva);
        when(pagoService.bloquearPago(51L)).thenReturn(pago);
        doThrow(new ConflictoNegocioException("Plazo vencido"))
                .when(reservaService).validarReenvio(reserva, 7L, ahora);

        assertThatThrownBy(() -> workflow.reenviar(51L, 7L, MetodoPago.PLIN, comprobante))
                .isInstanceOf(ConflictoNegocioException.class);

        verify(pagoService).bloquearPago(51L);
        verify(pagoService, org.mockito.Mockito.never()).reemplazarComprobante(any(), any(), any(), any());
        verifyNoInteractions(reservaConsultaService);
    }

    @Test
    void resolverSoportaConfirmarYCancelarSinAbono() {
        Reserva reserva = new Reserva();
        reserva.setId(51L);
        reserva.setPrecioTotal(new BigDecimal("800.00"));
        reserva.setEstado(EstadoReserva.CANCELADA);
        Pago pago = new Pago();
        ResolverPagoRequest cancelar = new ResolverPagoRequest(
                DecisionResolucion.CANCELAR_SIN_ABONO, 2, "No ingresó abono", null);
        PagoResumenResponse resumen = new PagoResumenResponse(
                100L, MetodoPago.YAPE, EstadoPago.RECHAZADO, ahora, 2, "Motivo");
        IndicadoresReserva indicadores = new IndicadoresReserva(null, true, false, false);

        when(reservaService.bloquearParaOperacion(51L)).thenReturn(reserva);
        when(pagoService.bloquearPago(51L)).thenReturn(pago);
        when(pagoService.obtenerResumen(51L)).thenReturn(resumen);
        when(reservaConsultaService.calcularIndicadores(reserva, resumen, 3L, true, ahora)).thenReturn(indicadores);

        PagoRevisionResponse respuesta = workflow.resolver(51L, 3L, cancelar);

        assertThat(respuesta.estadoReserva()).isEqualTo(EstadoReserva.CANCELADA);
        verify(pagoService).resolverPago(pago, cancelar, new BigDecimal("800.00"), 3L, ahora);
        verify(reservaService).cancelarSinAbono(reserva, 3L, "No ingresó abono", ahora);
    }
    @Test
    void completarDevolucionRespetaBloqueosYRegistraDecision() {

        Reserva reserva = new Reserva();
        reserva.setId(51L);
        reserva.setEstado(EstadoReserva.CANCELADA);

        Pago pago = new Pago();
        pago.setId(80L);
        pago.setReserva(reserva);
        pago.setEstado(EstadoPago.APROBADO);

        MultipartFile comprobante = mock(MultipartFile.class);

        CompletarDevolucionRequest datos =
                new CompletarDevolucionRequest(
                        MetodoPago.YAPE,
                        CuentaReceptora.BCP_01,
                        "001234",
                        null,
                        "Devolución coordinada"
                );

        DevolucionAdminResponse esperado =
                new DevolucionAdminResponse(
                        1L, 51L, 80L,
                        EstadoDevolucion.COMPLETADA,
                        new BigDecimal("500.00"),
                        ahora,
                        MetodoPago.YAPE,
                        CuentaReceptora.BCP_01,
                        "001234",
                        null,
                        3L,
                        ahora,
                        true
                );

        when(reservaService.bloquearParaOperacion(51L))
                .thenReturn(reserva);

        when(pagoService.bloquearPago(51L))
                .thenReturn(pago);

        when(devolucionService.completar(
                pago, datos, comprobante, 3L, ahora
        )).thenReturn(esperado);

        var resultado = workflow.completarDevolucion(
                51L, 3L, datos, comprobante
        );

        assertThat(resultado).isSameAs(esperado);

        InOrder orden = inOrder(
                reservaService,
                pagoService,
                devolucionService
        );

        orden.verify(reservaService)
                .bloquearParaOperacion(51L);

        orden.verify(pagoService)
                .bloquearPago(51L);

        orden.verify(devolucionService)
                .completar(pago, datos, comprobante, 3L, ahora);

        orden.verify(reservaService)
                .registrarDecisionDevolucion(
                        reserva, 3L, "Devolución coordinada", ahora
                );
    }
}
