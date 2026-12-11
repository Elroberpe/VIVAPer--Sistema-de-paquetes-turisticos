package com.visiontour.reserva;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.visiontour.destino.entity.Destino;
import com.visiontour.devolucion.service.DevolucionService;
import com.visiontour.pago.dto.PagoResumenResponse;
import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.pago.enums.MetodoPago;
import com.visiontour.pago.service.PagoService;
import com.visiontour.paquete.entity.PaqueteTuristico;
import com.visiontour.paquete.entity.SalidaProgramada;
import com.visiontour.paquete.repository.ItinerarioRepository;
import com.visiontour.paquete.repository.PaqueteServicioRepository;
import com.visiontour.reserva.dto.ReservaDetalleResponse;
import com.visiontour.reserva.entity.Reserva;
import com.visiontour.reserva.enums.EstadoReserva;
import com.visiontour.reserva.enums.ResultadoCierre;
import com.visiontour.reserva.port.DevolucionAperturaPort;
import com.visiontour.reserva.repository.ReservaDecisionRepository;
import com.visiontour.reserva.repository.ReservaRepository;
import com.visiontour.reserva.service.ReservaConsultaService;
import com.visiontour.reserva.service.ReservaService;
import com.visiontour.usuario.entity.Usuario;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Pruebas de resolución de ResultadoCierre y motivoObservacion para reservas canceladas en ReservaConsultaService.
 */
@ExtendWith(MockitoExtension.class)
class ReservaConsultaResultadoCierreTests {

    private static final ZoneId ZONA_LIMA = ZoneId.of("America/Lima");
    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 12, 18, 12, 0);

    @Mock
    private ReservaService reservaService;
    @Mock
    private PagoService pagoService;
    @Mock
    private ReservaRepository reservaRepository;
    @Mock
    private ReservaDecisionRepository reservaDecisionRepository;
    @Mock
    private PaqueteServicioRepository paqueteServicioRepository;
    @Mock
    private ItinerarioRepository itinerarioRepository;
    @Mock
    private DevolucionService devolucionService;
    @Mock
    private DevolucionAperturaPort devolucionPort;

    private ReservaConsultaService consultaService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(AHORA.atZone(ZONA_LIMA).toInstant(), ZONA_LIMA);
        consultaService = new ReservaConsultaService(
                reservaService, pagoService, reservaRepository, reservaDecisionRepository,
                paqueteServicioRepository, itinerarioRepository, clock, devolucionService, Optional.of(devolucionPort));
    }

    private Reserva reservaCancelada(Long id) {
        Destino destino = new Destino();
        destino.setNombre("Cusco");
        destino.setUbicacion("Cusco, Perú");

        PaqueteTuristico paquete = new PaqueteTuristico();
        paquete.setId(1L);
        paquete.setNombre("Cusco Mágico");
        paquete.setDuracionDias(3);
        paquete.setDestino(destino);

        SalidaProgramada salida = new SalidaProgramada();
        salida.setId(10L);
        salida.setPaquete(paquete);
        salida.setFechaSalida(LocalDate.of(2026, 12, 20));

        Usuario cliente = mock(Usuario.class);

        Reserva r = new Reserva();
        r.setId(id);
        r.setCliente(cliente);
        r.setSalida(salida);
        r.setCantidadPersonas(2);
        r.setPrecioUnitario(new BigDecimal("500.00"));
        r.setPrecioTotal(new BigDecimal("1000.00"));
        r.setEstado(EstadoReserva.CANCELADA);
        r.setFechaReserva(LocalDateTime.of(2026, 12, 1, 9, 0));
        return r;
    }

    @Test
    void canceladaConDevolucionExponeConDevolucionYSinMotivoDeSinAbono() {
        Reserva r = reservaCancelada(51L);
        when(pagoService.obtenerResumen(51L)).thenReturn(new PagoResumenResponse(
                81L, MetodoPago.YAPE, EstadoPago.APROBADO, LocalDateTime.of(2026, 12, 1, 9, 0), 1, null));
        when(devolucionPort.existeParaReserva(51L)).thenReturn(true);
        when(paqueteServicioRepository.findByPaqueteIdConDetalle(1L)).thenReturn(List.of());
        when(itinerarioRepository.findByPaqueteIdOrderByNumeroDiaAsc(1L)).thenReturn(List.of());

        ReservaDetalleResponse detalle = consultaService.construirDetalle(r, 7L, false, AHORA);

        assertThat(detalle.resultadoCierre()).isEqualTo(ResultadoCierre.CON_DEVOLUCION);
        assertThat(detalle.motivoObservacion()).isNull();
    }

    @Test
    void canceladaAprobadaSinDevolucionExponeSinDevolucionYSinMotivoDeSinAbono() {
        Reserva r = reservaCancelada(52L);
        when(pagoService.obtenerResumen(52L)).thenReturn(new PagoResumenResponse(
                82L, MetodoPago.YAPE, EstadoPago.APROBADO, LocalDateTime.of(2026, 12, 1, 9, 0), 1, null));
        when(devolucionPort.existeParaReserva(52L)).thenReturn(false);
        when(paqueteServicioRepository.findByPaqueteIdConDetalle(1L)).thenReturn(List.of());
        when(itinerarioRepository.findByPaqueteIdOrderByNumeroDiaAsc(1L)).thenReturn(List.of());

        ReservaDetalleResponse detalle = consultaService.construirDetalle(r, 7L, false, AHORA);

        assertThat(detalle.resultadoCierre()).isEqualTo(ResultadoCierre.SIN_DEVOLUCION);
        assertThat(detalle.motivoObservacion()).isNull();
    }

    @Test
    void canceladaRechazadaSinDevolucionMantieneSinAbonoYMotivoPublicoFijo() {
        Reserva r = reservaCancelada(53L);
        when(pagoService.obtenerResumen(53L)).thenReturn(new PagoResumenResponse(
                83L, MetodoPago.YAPE, EstadoPago.RECHAZADO, LocalDateTime.of(2026, 12, 1, 9, 0), 1, "Otro"));
        when(devolucionPort.existeParaReserva(53L)).thenReturn(false);
        when(paqueteServicioRepository.findByPaqueteIdConDetalle(1L)).thenReturn(List.of());
        when(itinerarioRepository.findByPaqueteIdOrderByNumeroDiaAsc(1L)).thenReturn(List.of());

        ReservaDetalleResponse detalle = consultaService.construirDetalle(r, 7L, false, AHORA);

        assertThat(detalle.resultadoCierre()).isEqualTo(ResultadoCierre.SIN_ABONO);
        assertThat(detalle.motivoObservacion()).isEqualTo("No se verificó ningún abono correspondiente a la reserva");
    }
}
