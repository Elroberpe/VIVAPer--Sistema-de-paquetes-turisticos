package com.visiontour.reserva;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.visiontour.destino.entity.Destino;
import com.visiontour.pago.dto.PagoHistorialResponse;
import com.visiontour.pago.dto.PagoResumenResponse;
import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.pago.enums.MetodoPago;
import com.visiontour.pago.service.PagoService;
import com.visiontour.paquete.entity.ItinerarioDia;
import com.visiontour.paquete.entity.PaqueteServicio;
import com.visiontour.paquete.entity.PaqueteTuristico;
import com.visiontour.paquete.entity.SalidaProgramada;
import com.visiontour.paquete.repository.ItinerarioRepository;
import com.visiontour.paquete.repository.PaqueteServicioRepository;
import com.visiontour.proveedor.entity.Proveedor;
import com.visiontour.proveedor.entity.ProveedorServicio;
import com.visiontour.servicio.entity.Servicio;
import com.visiontour.reserva.dto.IndicadoresReserva;
import com.visiontour.reserva.dto.ReservaDetalleResponse;
import com.visiontour.reserva.dto.ReservasPaginaResponse;
import com.visiontour.reserva.entity.Reserva;
import com.visiontour.reserva.entity.ReservaDecision;
import com.visiontour.reserva.enums.AccionReserva;
import com.visiontour.reserva.enums.EstadoReserva;
import com.visiontour.reserva.enums.ResultadoCierre;
import com.visiontour.reserva.repository.ReservaDecisionRepository;
import com.visiontour.reserva.repository.ReservaRepository;
import com.visiontour.reserva.service.ReservaConsultaService;
import com.visiontour.reserva.service.ReservaService;
import com.visiontour.usuario.entity.Usuario;
import com.visiontour.devolucion.service.DevolucionService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ReservaConsultaServiceTests {

    private static final ZoneId ZONA_LIMA = ZoneId.of("America/Lima");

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

    private Clock clock;
    private ReservaConsultaService service;

    @BeforeEach
    void setUp() {
        clock = Clock.fixed(
                LocalDateTime.of(2026, 12, 27, 10, 0, 0).atZone(ZONA_LIMA).toInstant(),
                ZONA_LIMA);
        service = new ReservaConsultaService(
                reservaService,
                pagoService,
                reservaRepository,
                reservaDecisionRepository,
                paqueteServicioRepository,
                itinerarioRepository,
                clock,
                devolucionService
        );
    }

    private Reserva crearReserva(Long id, Long clienteId, LocalDate fechaSalida, EstadoReserva estado) {
        Destino destino = new Destino();
        destino.setIdDestino(5L);
        destino.setNombre("Cusco");
        destino.setUbicacion("Cusco, Perú");

        PaqueteTuristico paquete = new PaqueteTuristico();
        paquete.setId(1L);
        paquete.setNombre("Machu Picchu Clásico");
        paquete.setSubtitulo("Descubre la ciudadela inca");
        paquete.setDuracionDias(3);
        paquete.setDestino(destino);

        SalidaProgramada salida = new SalidaProgramada();
        salida.setId(10L);
        salida.setPaquete(paquete);
        salida.setFechaSalida(fechaSalida);

        Usuario cliente = new Usuario("Ana", "Perez", "aperez", "999888777", "ana@mail.com", "hash", null, null);
        ReflectionTestUtils.setField(cliente, "id", clienteId);

        Reserva r = new Reserva();
        r.setId(id);
        r.setCliente(cliente);
        r.setSalida(salida);
        r.setCantidadPersonas(2);
        r.setPrecioUnitario(new BigDecimal("400.00"));
        r.setPrecioTotal(new BigDecimal("800.00"));
        r.setEstado(estado);
        r.setFechaReserva(LocalDateTime.of(2026, 12, 25, 9, 0, 0));
        return r;
    }

    @Test
    void obtenerDetalleClienteOcultaDetalleAdministrativoYPermiteReenvioSiVigente() {
        Reserva reserva = crearReserva(51L, 7L, LocalDate.of(2026, 12, 28), EstadoReserva.OBSERVADA);
        reserva.setFechaVencimientoCorreccion(LocalDateTime.of(2026, 12, 28, 10, 0, 0));

        PagoResumenResponse pago = new PagoResumenResponse(
                100L, MetodoPago.YAPE, EstadoPago.RECHAZADO,
                LocalDateTime.of(2026, 12, 25, 9, 0, 0), 1, "Captura borrosa");

        Servicio transporte = Servicio.builder().idServicio(1L).nombre("Transporte").estado(true).build();
        Proveedor provA = new Proveedor();
        provA.setIdProveedor(7L);
        provA.setNombre("Turismo Express");
        Proveedor provB = new Proveedor();
        provB.setIdProveedor(8L);
        provB.setNombre("Andes Bus");

        ProveedorServicio provServ1 = new ProveedorServicio();
        provServ1.setProveedor(provA);
        provServ1.setServicio(transporte);
        PaqueteServicio ps1 = new PaqueteServicio();
        ps1.setProveedorServicio(provServ1);

        ProveedorServicio provServ2 = new ProveedorServicio();
        provServ2.setProveedor(provB);
        provServ2.setServicio(transporte);
        PaqueteServicio ps2 = new PaqueteServicio();
        ps2.setProveedorServicio(provServ2);

        ItinerarioDia dia1 = new ItinerarioDia();
        dia1.setNumeroDia(1);
        dia1.setDescripcion("Llegada y traslado al hotel");

        when(reservaRepository.findById(51L)).thenReturn(Optional.of(reserva));
        when(pagoService.obtenerResumen(51L)).thenReturn(pago);
        when(paqueteServicioRepository.findByPaqueteIdConDetalle(1L)).thenReturn(List.of(ps1, ps2));
        when(itinerarioRepository.findByPaqueteIdOrderByNumeroDiaAsc(1L)).thenReturn(List.of(dia1));

        ReservaDetalleResponse detalle = service.obtenerDetalle(51L, 7L, false);

        assertThat(detalle.detalleAdministrativo()).isNull();
        assertThat(detalle.paqueteSubtitulo()).isEqualTo("Descubre la ciudadela inca");
        assertThat(detalle.paqueteImagen()).isEqualTo("/api/paquetes/1/imagen");
        assertThat(detalle.destinoNombre()).isEqualTo("Cusco");
        assertThat(detalle.destinoUbicacion()).isEqualTo("Cusco, Perú");
        assertThat(detalle.duracionDias()).isEqualTo(3);
        assertThat(detalle.duracionNoches()).isEqualTo(2);
        assertThat(detalle.fechaRetorno()).isEqualTo(LocalDate.of(2026, 12, 30));
        assertThat(detalle.fechaEnvioComprobante()).isEqualTo(LocalDateTime.of(2026, 12, 25, 9, 0, 0));
        assertThat(detalle.servicios()).hasSize(1);
        assertThat(detalle.servicios().get(0).nombre()).isEqualTo("Transporte");
        assertThat(detalle.itinerario()).hasSize(1);
        assertThat(detalle.itinerario().get(0).numeroDia()).isEqualTo(1);
        // El plazo efectivo expuesto es 28/12 00:00 (menor que 28/12 10:00)
        assertThat(detalle.fechaVencimientoCorreccion()).isEqualTo(LocalDateTime.of(2026, 12, 28, 0, 0, 0));
        assertThat(detalle.permiteReenvio()).isTrue();
        assertThat(detalle.motivoObservacion()).isEqualTo("Captura borrosa");
        verifyNoInteractions(reservaDecisionRepository);
    }

    @Test
    void obtenerDetalleAdminIncluyeHistorialYSiemprePermiteReenvioFalse() {
        Reserva reserva = crearReserva(51L, 7L, LocalDate.of(2026, 12, 28), EstadoReserva.CANCELADA);
        PagoResumenResponse pago = new PagoResumenResponse(
                100L, MetodoPago.YAPE, EstadoPago.RECHAZADO,
                LocalDateTime.of(2026, 12, 25, 9, 0, 0), 2, "Motivo interno previo");

        ReservaDecision ret = new ReservaDecision();
        ret.setAccion(AccionReserva.RETENCION);
        ret.setActorId(3L);
        ret.setMotivo("Posible abono");
        ret.setFecha(LocalDateTime.of(2026, 12, 26, 15, 0, 0));

        ReservaDecision cancel = new ReservaDecision();
        cancel.setAccion(AccionReserva.CANCELACION);
        cancel.setActorId(3L);
        cancel.setMotivo("Sin abono verificado en banco");
        cancel.setFecha(LocalDateTime.of(2026, 12, 27, 9, 0, 0));

        when(reservaRepository.findById(51L)).thenReturn(Optional.of(reserva));
        when(pagoService.obtenerResumen(51L)).thenReturn(pago);
        when(reservaDecisionRepository.findByReservaIdOrderByFechaAscIdAsc(51L)).thenReturn(List.of(ret, cancel));
        when(pagoService.obtenerHistorial(51L)).thenReturn(new PagoHistorialResponse(List.of(), null));

        ReservaDetalleResponse detalle = service.obtenerDetalle(51L, 3L, true);

        assertThat(detalle.permiteReenvio()).isFalse();
        assertThat(detalle.resultadoCierre()).isEqualTo(ResultadoCierre.SIN_ABONO);
        assertThat(detalle.motivoObservacion()).isEqualTo("No se verificó ningún abono correspondiente a la reserva");
        assertThat(detalle.detalleAdministrativo()).isNotNull();
        assertThat(detalle.detalleAdministrativo().clienteId()).isEqualTo(7L);
        assertThat(detalle.detalleAdministrativo().motivoRetencion()).isNull();
        assertThat(detalle.detalleAdministrativo().decisiones()).hasSize(2);
    }

    @Test
    void calcularIndicadoresAplicaExpiracionOrdinariaAntesDelScheduler() {
        Reserva reserva = crearReserva(51L, 7L, LocalDate.of(2026, 12, 28), EstadoReserva.OBSERVADA);
        reserva.setFechaVencimientoCorreccion(LocalDateTime.of(2026, 12, 27, 9, 0, 0));
        PagoResumenResponse pago = new PagoResumenResponse(
                100L, MetodoPago.YAPE, EstadoPago.RECHAZADO,
                LocalDateTime.of(2026, 12, 25, 9, 0, 0), 1, "Borrosa");

        // Clock está en 2026-12-27 10:00 (ya expiró el plazo ordinario de 09:00)
        IndicadoresReserva indicadores = service.calcularIndicadores(
                reserva, pago, 7L, false, LocalDateTime.now(clock));

        assertThat(indicadores.fechaVencimientoCorreccion()).isNull();
        assertThat(indicadores.requiereRevisionManual()).isFalse();
        assertThat(indicadores.permiteReenvio()).isFalse();
    }

    @Test
    void listarPropiasUsaLoteDeResumenesYReflejaRetencionEfectivaPorSalida() {
        // Salida es hoy 27/12/2026 -> pendiente tiene retención efectiva aunque no esté materializada en BD
        Reserva pendienteEnSalida = crearReserva(51L, 7L, LocalDate.of(2026, 12, 27), EstadoReserva.PENDIENTE);
        PageRequest pageable = PageRequest.of(0, 10);

        when(reservaRepository.findByClienteIdOrderByFechaReservaDescIdDesc(7L, pageable))
                .thenReturn(new PageImpl<>(List.of(pendienteEnSalida), pageable, 1));
        when(pagoService.obtenerResumenes(List.of(51L))).thenReturn(Map.of(
                51L, new PagoResumenResponse(100L, MetodoPago.PLIN, EstadoPago.EN_REVISION,
                        LocalDateTime.of(2026, 12, 25, 9, 0, 0), 1, null)));

        ReservasPaginaResponse pagina = service.listarPropias(7L, 0, 10);

        assertThat(pagina.totalElements()).isEqualTo(1L);
        assertThat(pagina.content()).hasSize(1);
        assertThat(pagina.content().get(0).requiereRevisionManual()).isTrue();
        assertThat(pagina.content().get(0).paqueteImagen()).isEqualTo("/api/paquetes/1/imagen");
        assertThat(pagina.content().get(0).destinoNombre()).isEqualTo("Cusco");
        assertThat(pagina.content().get(0).destinoUbicacion()).isEqualTo("Cusco, Perú");
    }
}
