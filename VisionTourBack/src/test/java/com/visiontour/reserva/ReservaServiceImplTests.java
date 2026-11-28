package com.visiontour.reserva;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.visiontour.common.exception.AccesoDenegadoNegocioException;
import com.visiontour.common.exception.ConflictoNegocioException;
import com.visiontour.common.exception.RecursoNoEncontradoException;
import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.paquete.entity.PaqueteTuristico;
import com.visiontour.paquete.entity.SalidaProgramada;
import com.visiontour.paquete.enums.EstadoPaquete;
import com.visiontour.paquete.enums.EstadoSalida;
import com.visiontour.paquete.repository.PaqueteRepository;
import com.visiontour.paquete.repository.SalidaProgramadaRepository;
import com.visiontour.reserva.entity.Reserva;
import com.visiontour.reserva.entity.ReservaDecision;
import com.visiontour.reserva.enums.AccionReserva;
import com.visiontour.reserva.enums.EstadoReserva;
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
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ReservaServiceImplTests {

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

    private Clock clock;
    private ReservaServiceImpl service;

    @BeforeEach
    void setUp() {
        clock = Clock.fixed(
                LocalDateTime.of(2026, 12, 27, 14, 0, 0).atZone(ZONA_LIMA).toInstant(),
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

    private PaqueteTuristico paquetePublicado(Long id, BigDecimal precio) {
        PaqueteTuristico p = new PaqueteTuristico();
        p.setId(id);
        p.setNombre("Machu Picchu Clásico");
        p.setPrecio(precio);
        p.setEstado(EstadoPaquete.PUBLICADO);
        return p;
    }

    private SalidaProgramada salidaDisponible(Long id, PaqueteTuristico paquete, LocalDate fechaSalida, int cupos) {
        SalidaProgramada s = new SalidaProgramada();
        s.setId(id);
        s.setPaquete(paquete);
        s.setFechaSalida(fechaSalida);
        s.setCuposTotales(cupos);
        s.setEstado(EstadoSalida.DISPONIBLE);
        return s;
    }

    private Usuario cliente(Long id) {
        Usuario u = mock(Usuario.class);
        when(u.getId()).thenReturn(id);
        return u;
    }

    private Reserva reservaBase(Long id, Long clienteId, SalidaProgramada salida, EstadoReserva estado) {
        Reserva r = new Reserva();
        r.setId(id);
        r.setCliente(cliente(clienteId));
        r.setSalida(salida);
        r.setCantidadPersonas(2);
        r.setPrecioUnitario(new BigDecimal("400.00"));
        r.setPrecioTotal(new BigDecimal("800.00"));
        r.setEstado(estado);
        r.setFechaReserva(LocalDateTime.of(2026, 12, 25, 9, 0, 0));
        return r;
    }

    @Test
    void bloquearSalidaParaCreacionRespetaOrdenPaqueteLuegoSalida() {
        PaqueteTuristico paquete = paquetePublicado(1L, new BigDecimal("400.00"));
        SalidaProgramada salida = salidaDisponible(10L, paquete, LocalDate.of(2026, 12, 28), 15);

        when(salidaProgramadaRepository.findPaqueteIdBySalidaId(10L)).thenReturn(Optional.of(1L));
        when(paqueteRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(paquete));
        when(salidaProgramadaRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(salida));

        service.bloquearSalidaParaCreacion(10L);

        InOrder orden = inOrder(salidaProgramadaRepository, paqueteRepository);
        orden.verify(salidaProgramadaRepository).findPaqueteIdBySalidaId(10L);
        orden.verify(paqueteRepository).findByIdForUpdate(1L);
        orden.verify(salidaProgramadaRepository).findByIdForUpdate(10L);
    }

    @Test
    void bloquearParaOperacionRespetaOrdenSalidaLuegoReserva() {
        PaqueteTuristico paquete = paquetePublicado(1L, new BigDecimal("400.00"));
        SalidaProgramada salida = salidaDisponible(10L, paquete, LocalDate.of(2026, 12, 28), 15);
        Reserva reserva = new Reserva();
        reserva.setId(51L);

        when(reservaRepository.findSalidaIdByReservaId(51L)).thenReturn(Optional.of(10L));
        when(salidaProgramadaRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(salida));
        when(reservaRepository.findByIdForUpdate(51L)).thenReturn(Optional.of(reserva));

        Reserva resultado = service.bloquearParaOperacion(51L);

        assertThat(resultado).isSameAs(reserva);
        InOrder orden = inOrder(reservaRepository, salidaProgramadaRepository);
        orden.verify(reservaRepository).findSalidaIdByReservaId(51L);
        orden.verify(salidaProgramadaRepository).findByIdForUpdate(10L);
        orden.verify(reservaRepository).findByIdForUpdate(51L);
    }

    @Test
    void crearPendienteValidaPrecioCuposYPersisteReservaPendiente() {
        PaqueteTuristico paquete = paquetePublicado(1L, new BigDecimal("400.00"));
        SalidaProgramada salida = salidaDisponible(10L, paquete, LocalDate.of(2026, 12, 28), 15);
        Usuario cli = new Usuario("Ana", "Perez", "aperez", "999888777", "ana@mail.com", "hash", null, null);
        ReflectionTestUtils.setField(cli, "id", 7L);
        LocalDateTime ahora = LocalDateTime.of(2026, 12, 26, 23, 59, 0);

        when(usuarioRepository.findById(7L)).thenReturn(Optional.of(cli));
        when(salidaProgramadaRepository.findPaqueteIdBySalidaId(10L)).thenReturn(Optional.of(1L));
        when(paqueteRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(paquete));
        when(salidaProgramadaRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(salida));
        when(disponibilidadSalidaService.calcularCuposOcupados(10L, ahora)).thenReturn(13L);
        when(reservaRepository.save(any(Reserva.class))).thenAnswer(inv -> {
            Reserva guardada = inv.getArgument(0);
            guardada.setId(51L);
            return guardada;
        });

        Reserva creada = service.crearPendiente(7L, 10L, 2, new BigDecimal("400.0"), ahora);

        assertThat(creada.getId()).isEqualTo(51L);
        assertThat(creada.getEstado()).isEqualTo(EstadoReserva.PENDIENTE);
        assertThat(creada.getPrecioUnitario()).isEqualByComparingTo("400.00");
        assertThat(creada.getPrecioTotal()).isEqualByComparingTo("800.00");
        assertThat(creada.isReenvioUtilizado()).isFalse();
        assertThat(creada.isRequiereRevisionManual()).isFalse();
    }

    @Test
    void crearPendienteRechazaPrecioCambiadoPlazoCerradoCuposYDesbordamiento() {
        PaqueteTuristico paquete = paquetePublicado(1L, new BigDecimal("450.00"));
        SalidaProgramada salida = salidaDisponible(10L, paquete, LocalDate.of(2026, 12, 28), 15);
        Usuario cli = new Usuario("Ana", "Perez", "aperez", "999888777", "ana@mail.com", "hash", null, null);
        ReflectionTestUtils.setField(cli, "id", 7L);

        when(usuarioRepository.findById(7L)).thenReturn(Optional.of(cli));
        when(salidaProgramadaRepository.findPaqueteIdBySalidaId(10L)).thenReturn(Optional.of(1L));
        when(paqueteRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(paquete));
        when(salidaProgramadaRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(salida));

        // Precio cambiado -> 409 PRECIO_CAMBIADO
        LocalDateTime enPlazo = LocalDateTime.of(2026, 12, 26, 10, 0);
        assertThatThrownBy(() -> service.crearPendiente(7L, 10L, 2, new BigDecimal("400.00"), enPlazo))
                .isInstanceOf(ConflictoNegocioException.class)
                .extracting("codigo").isEqualTo("PRECIO_CAMBIADO");

        // Plazo cerrado (27/12 para salida 28/12) -> 409 PLAZO_RESERVA_CERRADO
        LocalDateTime fueraDePlazo = LocalDateTime.of(2026, 12, 27, 0, 0);
        assertThatThrownBy(() -> service.crearPendiente(7L, 10L, 2, new BigDecimal("450.00"), fueraDePlazo))
                .isInstanceOf(ConflictoNegocioException.class)
                .extracting("codigo").isEqualTo("PLAZO_RESERVA_CERRADO");

        // Cupos insuficientes -> 409 CUPOS_INSUFICIENTES
        when(disponibilidadSalidaService.calcularCuposOcupados(10L, enPlazo)).thenReturn(14L);
        assertThatThrownBy(() -> service.crearPendiente(7L, 10L, 2, new BigDecimal("450.00"), enPlazo))
                .isInstanceOf(ConflictoNegocioException.class)
                .extracting("codigo").isEqualTo("CUPOS_INSUFICIENTES");

        // Desbordamiento DECIMAL(12,2)
        paquete.setPrecio(new BigDecimal("99999999.99"));
        assertThatThrownBy(() -> service.crearPendiente(7L, 10L, 101, new BigDecimal("99999999.99"), enPlazo))
                .isInstanceOf(SolicitudInvalidaException.class);
    }

    @Test
    void observarReservaPrimeraVezAntesSalidaAbre24HorasSinRetener() {
        PaqueteTuristico paquete = paquetePublicado(1L, new BigDecimal("400.00"));
        SalidaProgramada salida = salidaDisponible(10L, paquete, LocalDate.of(2026, 12, 28), 15);
        Reserva reserva = new Reserva();
        reserva.setId(51L);
        reserva.setSalida(salida);
        reserva.setEstado(EstadoReserva.PENDIENTE);
        LocalDateTime ahora = LocalDateTime.of(2026, 12, 26, 14, 0, 0);

        service.observarReserva(reserva, 3L, false, "Captura borrosa", ahora);

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.OBSERVADA);
        assertThat(reserva.getFechaVencimientoCorreccion()).isEqualTo(LocalDateTime.of(2026, 12, 27, 14, 0, 0));
        assertThat(reserva.isRequiereRevisionManual()).isFalse();
        verify(reservaDecisionRepository, never()).save(any());
    }

    @Test
    void observarReservaConRetencionSolicitadaOSegundoRechazoRegistraRetencion() {
        PaqueteTuristico paquete = paquetePublicado(1L, new BigDecimal("400.00"));
        SalidaProgramada salida = salidaDisponible(10L, paquete, LocalDate.of(2026, 12, 28), 15);
        Reserva reserva = new Reserva();
        reserva.setId(51L);
        reserva.setSalida(salida);
        reserva.setEstado(EstadoReserva.PENDIENTE);
        reserva.setReenvioUtilizado(true);
        LocalDateTime ahora = LocalDateTime.of(2026, 12, 26, 15, 0, 0);

        service.observarReserva(reserva, 3L, false, "Comprobante ilegible", ahora);

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.OBSERVADA);
        assertThat(reserva.getFechaVencimientoCorreccion()).isNull();
        assertThat(reserva.isRequiereRevisionManual()).isTrue();

        ArgumentCaptor<ReservaDecision> captor = ArgumentCaptor.forClass(ReservaDecision.class);
        verify(reservaDecisionRepository).save(captor.capture());
        assertThat(captor.getValue().getAccion()).isEqualTo(AccionReserva.RETENCION);
        assertThat(captor.getValue().getActorId()).isEqualTo(3L);
        assertThat(captor.getValue().getMotivo()).isEqualTo("Segundo comprobante rechazado");
    }

    @Test
    void validarYRegistrarReenvioConservaRetencionPreviaYLimpiaPlazo() {
        PaqueteTuristico paquete = paquetePublicado(1L, new BigDecimal("400.00"));
        SalidaProgramada salida = salidaDisponible(10L, paquete, LocalDate.of(2026, 12, 28), 15);
        Reserva reserva = reservaBase(51L, 7L, salida, EstadoReserva.OBSERVADA);
        reserva.setFechaVencimientoCorreccion(LocalDateTime.of(2026, 12, 28, 10, 0, 0));
        reserva.setRequiereRevisionManual(true);

        // El límite efectivo es 28/12 00:00 (menor que 28/12 10:00). A las 27/12 23:59 aún permite.
        service.validarReenvio(reserva, 7L, LocalDateTime.of(2026, 12, 27, 23, 59, 0));
        // Justo a las 28/12 00:00 ya cerró por igualdad.
        assertThatThrownBy(() -> service.validarReenvio(reserva, 7L, LocalDateTime.of(2026, 12, 28, 0, 0, 0)))
                .isInstanceOf(ConflictoNegocioException.class);
        // Otro cliente recibe 403.
        assertThatThrownBy(() -> service.validarReenvio(reserva, 99L, LocalDateTime.of(2026, 12, 27, 12, 0, 0)))
                .isInstanceOf(AccesoDenegadoNegocioException.class);

        service.registrarReenvio(reserva);
        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.PENDIENTE);
        assertThat(reserva.isReenvioUtilizado()).isTrue();
        assertThat(reserva.getFechaVencimientoCorreccion()).isNull();
        assertThat(reserva.isRequiereRevisionManual()).isTrue();
    }

    @Test
    void confirmarYCancelarSinAbonoLimpianRetencionYPlazo() {
        PaqueteTuristico paquete = paquetePublicado(1L, new BigDecimal("400.00"));
        SalidaProgramada salida = salidaDisponible(10L, paquete, LocalDate.of(2026, 12, 28), 15);

        Reserva paraConfirmar = new Reserva();
        paraConfirmar.setId(51L);
        paraConfirmar.setSalida(salida);
        paraConfirmar.setEstado(EstadoReserva.OBSERVADA);
        paraConfirmar.setRequiereRevisionManual(true);
        paraConfirmar.setFechaVencimientoCorreccion(LocalDateTime.of(2026, 12, 27, 14, 0, 0));

        service.confirmarReserva(paraConfirmar, 3L, true, "Abono verificado", LocalDateTime.of(2026, 12, 27, 20, 0, 0));
        assertThat(paraConfirmar.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(paraConfirmar.isRequiereRevisionManual()).isFalse();
        assertThat(paraConfirmar.getFechaVencimientoCorreccion()).isNull();

        Reserva paraCancelar = new Reserva();
        paraCancelar.setId(52L);
        paraCancelar.setSalida(salida);
        paraCancelar.setEstado(EstadoReserva.OBSERVADA);
        paraCancelar.setRequiereRevisionManual(true);

        service.cancelarSinAbono(paraCancelar, 3L, "Sin ingreso bancario", LocalDateTime.of(2026, 12, 28, 10, 0, 0));
        assertThat(paraCancelar.getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(paraCancelar.isRequiereRevisionManual()).isFalse();
    }

    @Test
    void retenerReservaRechazaSiYaRetenidaOSiVencioOrdinariamente() {
        PaqueteTuristico paquete = paquetePublicado(1L, new BigDecimal("400.00"));
        SalidaProgramada salida = salidaDisponible(10L, paquete, LocalDate.of(2026, 12, 28), 15);

        Reserva vencidaSinMaterializar = new Reserva();
        vencidaSinMaterializar.setId(51L);
        vencidaSinMaterializar.setSalida(salida);
        vencidaSinMaterializar.setEstado(EstadoReserva.OBSERVADA);
        vencidaSinMaterializar.setFechaVencimientoCorreccion(LocalDateTime.of(2026, 12, 27, 14, 0, 0));

        assertThatThrownBy(() -> service.retenerReserva(
                vencidaSinMaterializar, 3L, "Tarde", LocalDateTime.of(2026, 12, 27, 14, 0, 0)))
                .isInstanceOf(ConflictoNegocioException.class);

        Reserva abierta = new Reserva();
        abierta.setId(52L);
        abierta.setSalida(salida);
        abierta.setEstado(EstadoReserva.PENDIENTE);
        service.retenerReserva(abierta, 3L, "Posible abono", LocalDateTime.of(2026, 12, 27, 10, 0, 0));
        assertThat(abierta.isRequiereRevisionManual()).isTrue();

        assertThatThrownBy(() -> service.retenerReserva(abierta, 3L, "Repetida", LocalDateTime.of(2026, 12, 27, 11, 0, 0)))
                .isInstanceOf(ConflictoNegocioException.class);
    }

    @Test
    void procesarLimitesAplicaVencimientoOrdinarioInclusoDespuesDeSalida() {
        PaqueteTuristico paquete = paquetePublicado(1L, new BigDecimal("400.00"));
        SalidaProgramada salida = salidaDisponible(10L, paquete, LocalDate.of(2026, 12, 28), 15);
        Reserva observada = new Reserva();
        observada.setId(51L);
        observada.setSalida(salida);
        observada.setEstado(EstadoReserva.OBSERVADA);
        observada.setFechaVencimientoCorreccion(LocalDateTime.of(2026, 12, 27, 14, 0, 0));

        // Reloj fijado en 2026-12-27 14:00:00 (igualdad exacta del plazo 24h)
        when(reservaRepository.findSalidaIdByReservaId(51L)).thenReturn(Optional.of(10L));
        when(salidaProgramadaRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(salida));
        when(reservaRepository.findByIdForUpdate(51L)).thenReturn(Optional.of(observada));

        service.procesarLimites(51L);

        assertThat(observada.getEstado()).isEqualTo(EstadoReserva.VENCIDA);
        assertThat(observada.getFechaVencimientoCorreccion()).isNull();

        ArgumentCaptor<ReservaDecision> captor = ArgumentCaptor.forClass(ReservaDecision.class);
        verify(reservaDecisionRepository).save(captor.capture());
        assertThat(captor.getValue().getAccion()).isEqualTo(AccionReserva.VENCIMIENTO);
        assertThat(captor.getValue().getActorId()).isNull();
    }

    @Test
    void procesarLimitesRetieneAlLlegarDiaDeSalidaCuandoPlazoCoincideOEsPosterior() {
        PaqueteTuristico paquete = paquetePublicado(1L, new BigDecimal("400.00"));
        SalidaProgramada salida = salidaDisponible(10L, paquete, LocalDate.of(2026, 12, 28), 15);
        Reserva observada = new Reserva();
        observada.setId(51L);
        observada.setSalida(salida);
        observada.setEstado(EstadoReserva.OBSERVADA);
        // Igualdad con 28/12 00:00 -> gana límite de salida -> retención, no vencimiento.
        observada.setFechaVencimientoCorreccion(LocalDateTime.of(2026, 12, 28, 0, 0, 0));

        Clock relojSalida = Clock.fixed(
                LocalDateTime.of(2026, 12, 28, 0, 0, 0).atZone(ZONA_LIMA).toInstant(),
                ZONA_LIMA);
        ReservaServiceImpl serviceEnSalida = new ReservaServiceImpl(
                reservaRepository, reservaDecisionRepository, paqueteRepository,
                salidaProgramadaRepository, usuarioRepository, disponibilidadSalidaService, relojSalida);

        when(reservaRepository.findSalidaIdByReservaId(51L)).thenReturn(Optional.of(10L));
        when(salidaProgramadaRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(salida));
        when(reservaRepository.findByIdForUpdate(51L)).thenReturn(Optional.of(observada));

        serviceEnSalida.procesarLimites(51L);

        assertThat(observada.getEstado()).isEqualTo(EstadoReserva.OBSERVADA);
        assertThat(observada.isRequiereRevisionManual()).isTrue();
        assertThat(observada.getFechaVencimientoCorreccion()).isNull();

        ArgumentCaptor<ReservaDecision> captor = ArgumentCaptor.forClass(ReservaDecision.class);
        verify(reservaDecisionRepository).save(captor.capture());
        assertThat(captor.getValue().getAccion()).isEqualTo(AccionReserva.RETENCION);
        assertThat(captor.getValue().getActorId()).isNull();
    }

    @Test
    void verificarAccesoPermiteDuenoYAdminRechazaOtroClienteY404Inexistente() {
        PaqueteTuristico paquete = paquetePublicado(1L, new BigDecimal("400.00"));
        SalidaProgramada salida = salidaDisponible(10L, paquete, LocalDate.of(2026, 12, 28), 15);
        Usuario u = new Usuario("Ana", "Perez", "aperez", "999888777", "ana@mail.com", "hash", null, null);
        ReflectionTestUtils.setField(u, "id", 7L);
        Reserva reserva = new Reserva();
        reserva.setId(51L);
        reserva.setCliente(u);
        reserva.setSalida(salida);

        when(reservaRepository.findById(51L)).thenReturn(Optional.of(reserva));
        when(reservaRepository.findById(999L)).thenReturn(Optional.empty());

        service.verificarAcceso(51L, 7L, false);
        service.verificarAcceso(51L, 99L, true);

        assertThatThrownBy(() -> service.verificarAcceso(51L, 8L, false))
                .isInstanceOf(AccesoDenegadoNegocioException.class);
        assertThatThrownBy(() -> service.verificarAcceso(999L, 7L, false))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }
}
