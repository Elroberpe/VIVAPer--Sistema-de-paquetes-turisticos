package com.visiontour.reserva;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.visiontour.common.exception.ConflictoNegocioException;
import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.paquete.entity.PaqueteTuristico;
import com.visiontour.paquete.entity.SalidaProgramada;
import com.visiontour.paquete.enums.EstadoPaquete;
import com.visiontour.paquete.enums.EstadoSalida;
import com.visiontour.paquete.repository.PaqueteRepository;
import com.visiontour.paquete.repository.SalidaProgramadaRepository;
import com.visiontour.reserva.dto.ResultadoCancelacion;
import com.visiontour.reserva.entity.Reserva;
import com.visiontour.reserva.entity.ReservaDecision;
import com.visiontour.reserva.enums.AccionReserva;
import com.visiontour.reserva.enums.EstadoReserva;
import com.visiontour.reserva.enums.ResultadoCierre;
import com.visiontour.reserva.repository.ReservaDecisionRepository;
import com.visiontour.reserva.repository.ReservaRepository;
import com.visiontour.reserva.service.DisponibilidadSalidaService;
import com.visiontour.reserva.service.impl.ReservaServiceImpl;
import com.visiontour.usuario.entity.Usuario;
import com.visiontour.usuario.repository.UsuarioRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Pruebas unitarias de reglas de negocio para #7 Cancelación de reserva en ReservaServiceImpl.
 */
@ExtendWith(MockitoExtension.class)
class ReservaCancelacionServiceTests {

    private static final ZoneId ZONA_LIMA = ZoneId.of("America/Lima");

    @Mock
    private ReservaRepository reservaRepository;
    @Mock
    private ReservaDecisionRepository reservaDecisionRepository;
    @Mock
    private PaqueteRepository paqueteRepository;
    @Mock
    private SalidaProgramadaRepository salidaProgramadaRepository;
    @Mock
    private UsuarioRepository usuarioRepository;
    @Mock
    private DisponibilidadSalidaService disponibilidadSalidaService;

    private ReservaServiceImpl service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(
                LocalDateTime.of(2026, 12, 13, 10, 0, 0).atZone(ZONA_LIMA).toInstant(),
                ZONA_LIMA);
        service = new ReservaServiceImpl(
                reservaRepository,
                reservaDecisionRepository,
                paqueteRepository,
                salidaProgramadaRepository,
                usuarioRepository,
                disponibilidadSalidaService,
                clock);
    }

    private Reserva crearReserva(EstadoReserva estado, LocalDate fechaSalida, BigDecimal total, boolean retenida) {
        PaqueteTuristico paquete = new PaqueteTuristico();
        paquete.setId(1L);
        paquete.setNombre("Cusco Mágico");
        paquete.setPrecio(total);
        paquete.setEstado(EstadoPaquete.PUBLICADO);

        SalidaProgramada salida = new SalidaProgramada();
        salida.setId(10L);
        salida.setPaquete(paquete);
        salida.setFechaSalida(fechaSalida);
        salida.setCuposTotales(15);
        salida.setEstado(EstadoSalida.DISPONIBLE);

        Usuario cliente = mock(Usuario.class);

        Reserva r = new Reserva();
        r.setId(51L);
        r.setCliente(cliente);
        r.setSalida(salida);
        r.setCantidadPersonas(2);
        r.setPrecioUnitario(total);
        r.setPrecioTotal(total);
        r.setEstado(estado);
        r.setRequiereRevisionManual(retenida);
        r.setFechaReserva(LocalDateTime.of(2026, 12, 1, 9, 0));
        return r;
    }

    @Test
    void cancelarConfirmadaCon7DiasOMasCalcula100PorCiento() {
        Reserva r = crearReserva(EstadoReserva.CONFIRMADA, LocalDate.of(2026, 12, 20), new BigDecimal("1000.00"), false);
        LocalDateTime ahora = LocalDateTime.of(2026, 12, 13, 10, 0);

        ResultadoCancelacion res = service.cancelarReserva(r, 99L, "  Cliente desistió por WhatsApp  ", null, ahora);

        assertThat(r.getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(r.isRequiereRevisionManual()).isFalse();
        assertThat(r.getFechaVencimientoCorreccion()).isNull();
        assertThat(res.resultadoCierre()).isEqualTo(ResultadoCierre.CON_DEVOLUCION);
        assertThat(res.requiereDevolucion()).isTrue();
        assertThat(res.porcentajeAplicado()).isEqualTo(100);
        assertThat(res.montoDevuelto()).isEqualByComparingTo("1000.00");
        assertThat(res.esRetenidaConAbono()).isFalse();

        ArgumentCaptor<ReservaDecision> decisionCaptor = ArgumentCaptor.forClass(ReservaDecision.class);
        verify(reservaDecisionRepository).save(decisionCaptor.capture());
        assertThat(decisionCaptor.getValue().getAccion()).isEqualTo(AccionReserva.CANCELACION);
        assertThat(decisionCaptor.getValue().getActorId()).isEqualTo(99L);
        assertThat(decisionCaptor.getValue().getMotivo()).isEqualTo("Cliente desistió por WhatsApp");
    }

    @Test
    void cancelarConfirmadaEntre3Y6DiasCalcula70PorCientoConRedondeoHalfUp() {
        Reserva r6Dias = crearReserva(EstadoReserva.CONFIRMADA, LocalDate.of(2026, 12, 20), new BigDecimal("799.00"), false);
        ResultadoCancelacion res6 = service.cancelarReserva(
                r6Dias, 99L, "Cancelación a 6 días", null, LocalDateTime.of(2026, 12, 14, 15, 0));

        assertThat(res6.resultadoCierre()).isEqualTo(ResultadoCierre.CON_DEVOLUCION);
        assertThat(res6.requiereDevolucion()).isTrue();
        assertThat(res6.porcentajeAplicado()).isEqualTo(70);
        assertThat(res6.montoDevuelto()).isEqualByComparingTo("559.30");

        // Frontera exacta de 3 días con redondeo HALF_UP (100.05 * 0.70 = 70.035 -> 70.04)
        Reserva r3Dias = crearReserva(EstadoReserva.CONFIRMADA, LocalDate.of(2026, 12, 20), new BigDecimal("100.05"), false);
        ResultadoCancelacion res3 = service.cancelarReserva(
                r3Dias, 99L, "Cancelación a 3 días", null, LocalDateTime.of(2026, 12, 17, 23, 59));

        assertThat(res3.porcentajeAplicado()).isEqualTo(70);
        assertThat(res3.montoDevuelto()).isEqualByComparingTo("70.04");
    }

    @Test
    void cancelarConfirmadaCon1O2DiasCancelaSinDevolucion() {
        Reserva r2Dias = crearReserva(EstadoReserva.CONFIRMADA, LocalDate.of(2026, 12, 20), new BigDecimal("1000.00"), false);
        ResultadoCancelacion res2 = service.cancelarReserva(
                r2Dias, 99L, "Aviso 2 días antes", null, LocalDateTime.of(2026, 12, 18, 12, 0));

        assertThat(r2Dias.getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(res2.resultadoCierre()).isEqualTo(ResultadoCierre.SIN_DEVOLUCION);
        assertThat(res2.requiereDevolucion()).isFalse();
        assertThat(res2.porcentajeAplicado()).isEqualTo(0);
        assertThat(res2.montoDevuelto()).isNull();

        Reserva r1Dia = crearReserva(EstadoReserva.CONFIRMADA, LocalDate.of(2026, 12, 20), new BigDecimal("1000.00"), false);
        ResultadoCancelacion res1 = service.cancelarReserva(
                r1Dia, 99L, "Aviso 1 día antes", null, LocalDateTime.of(2026, 12, 19, 22, 0));

        assertThat(res1.resultadoCierre()).isEqualTo(ResultadoCierre.SIN_DEVOLUCION);
        assertThat(res1.requiereDevolucion()).isFalse();
    }

    @Test
    void cancelarConfirmadaEnODespuesDeSalidaLanzaConflicto() {
        Reserva rMismoDia = crearReserva(EstadoReserva.CONFIRMADA, LocalDate.of(2026, 12, 20), new BigDecimal("1000.00"), false);
        assertThatThrownBy(() -> service.cancelarReserva(
                rMismoDia, 99L, "Intento tardío", null, LocalDateTime.of(2026, 12, 20, 0, 0)))
                .isInstanceOf(ConflictoNegocioException.class)
                .extracting("codigo").isEqualTo("SALIDA_YA_INICIADA");

        Reserva rPasada = crearReserva(EstadoReserva.CONFIRMADA, LocalDate.of(2026, 12, 20), new BigDecimal("1000.00"), false);
        assertThatThrownBy(() -> service.cancelarReserva(
                rPasada, 99L, "Viaje pasado", null, LocalDateTime.of(2026, 12, 22, 10, 0)))
                .isInstanceOf(ConflictoNegocioException.class)
                .extracting("codigo").isEqualTo("SALIDA_YA_INICIADA");

        verify(reservaRepository, never()).save(any());
    }

    @Test
    void cancelarConfirmadaConMontoDevolucionManualLanza400() {
        Reserva r = crearReserva(EstadoReserva.CONFIRMADA, LocalDate.of(2026, 12, 20), new BigDecimal("1000.00"), false);
        assertThatThrownBy(() -> service.cancelarReserva(
                r, 99L, "Cancelación", new BigDecimal("500.00"), LocalDateTime.of(2026, 12, 10, 10, 0)))
                .isInstanceOf(SolicitudInvalidaException.class);
    }

    @Test
    void cancelarRetenidaConAbonoParcialYTrasSalidaCalcula100PorCientoDelMontoDevolucion() {
        Reserva r = crearReserva(EstadoReserva.OBSERVADA, LocalDate.of(2026, 12, 20), new BigDecimal("1000.00"), true);
        r.setFechaVencimientoCorreccion(LocalDateTime.of(2026, 12, 19, 10, 0));

        // Incluso después de la fecha de salida, una retenida con dinero recibido sí puede cerrarse con devolución.
        ResultadoCancelacion res = service.cancelarReserva(
                r, 99L, "Abono parcial sin servicio", new BigDecimal("400.00"), LocalDateTime.of(2026, 12, 21, 11, 0));

        assertThat(r.getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(r.isRequiereRevisionManual()).isFalse();
        assertThat(r.getFechaVencimientoCorreccion()).isNull();
        assertThat(res.resultadoCierre()).isEqualTo(ResultadoCierre.CON_DEVOLUCION);
        assertThat(res.requiereDevolucion()).isTrue();
        assertThat(res.porcentajeAplicado()).isEqualTo(100);
        assertThat(res.montoDevuelto()).isEqualByComparingTo("400.00");
        assertThat(res.esRetenidaConAbono()).isTrue();
    }

    @Test
    void cancelarRetenidaSinMontoDevolucionOEstadosNoElegiblesFalla() {
        Reserva retenida = crearReserva(EstadoReserva.PENDIENTE, LocalDate.of(2026, 12, 20), new BigDecimal("1000.00"), true);
        assertThatThrownBy(() -> service.cancelarReserva(
                retenida, 99L, "Motivo", null, LocalDateTime.of(2026, 12, 15, 10, 0)))
                .isInstanceOf(SolicitudInvalidaException.class);

        Reserva abiertaSinRetencion = crearReserva(EstadoReserva.PENDIENTE, LocalDate.of(2026, 12, 20), new BigDecimal("1000.00"), false);
        assertThatThrownBy(() -> service.cancelarReserva(
                abiertaSinRetencion, 99L, "Motivo", new BigDecimal("400.00"), LocalDateTime.of(2026, 12, 15, 10, 0)))
                .isInstanceOf(ConflictoNegocioException.class)
                .extracting("codigo").isEqualTo("CANCELACION_NO_ELEGIBLE");

        Reserva vencida = crearReserva(EstadoReserva.VENCIDA, LocalDate.of(2026, 12, 20), new BigDecimal("1000.00"), false);
        assertThatThrownBy(() -> service.cancelarReserva(
                vencida, 99L, "Motivo", null, LocalDateTime.of(2026, 12, 15, 10, 0)))
                .isInstanceOf(ConflictoNegocioException.class)
                .extracting("codigo").isEqualTo("CANCELACION_NO_ELEGIBLE");
    }
}
