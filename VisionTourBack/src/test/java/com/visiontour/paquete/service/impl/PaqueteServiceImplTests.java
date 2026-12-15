package com.visiontour.paquete.service.impl;

import com.visiontour.common.exception.ConflictoNegocioException;
import com.visiontour.common.exception.RecursoNoEncontradoException;
import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.destino.entity.Destino;
import com.visiontour.destino.repository.DestinoRepository;
import com.visiontour.paquete.dto.ActualizarPaqueteRequest;
import com.visiontour.paquete.dto.CambiarEstadoPaqueteRequest;
import com.visiontour.paquete.dto.CrearPaqueteRequest;
import com.visiontour.paquete.dto.ItinerarioDiaRequest;
import com.visiontour.paquete.dto.PaqueteDetallePublicoResponse;
import com.visiontour.paquete.dto.PaqueteDetalleResponse;
import com.visiontour.paquete.dto.PaqueteFiltroRequest;
import com.visiontour.paquete.dto.PaqueteImagenResponse;
import com.visiontour.paquete.dto.PaquetePublicoFiltroRequest;
import com.visiontour.paquete.dto.PaqueteServicioRequest;
import com.visiontour.paquete.dto.PaquetesPaginaResponse;
import com.visiontour.paquete.dto.ProveedorServicioDisponibleResponse;
import com.visiontour.paquete.dto.SalidaProgramadaRequest;
import com.visiontour.paquete.dto.SalidaProgramadaResponse;
import com.visiontour.paquete.entity.ItinerarioDia;
import com.visiontour.paquete.entity.PaqueteServicio;
import com.visiontour.paquete.entity.PaqueteTuristico;
import com.visiontour.paquete.entity.SalidaProgramada;
import com.visiontour.paquete.enums.EstadoPaquete;
import com.visiontour.paquete.enums.EstadoSalida;
import com.visiontour.paquete.port.PaqueteImagenStorage;
import com.visiontour.paquete.port.PaqueteReservasPort;
import com.visiontour.paquete.repository.ItinerarioRepository;
import com.visiontour.paquete.repository.PaqueteRepository;
import com.visiontour.paquete.repository.PaqueteServicioRepository;
import com.visiontour.paquete.repository.SalidaProgramadaRepository;
import com.visiontour.proveedor.entity.Proveedor;
import com.visiontour.proveedor.entity.ProveedorServicio;
import com.visiontour.proveedor.repository.ProveedorServicioRepository;
import com.visiontour.reserva.dto.DisponibilidadSalidaResponse;
import com.visiontour.reserva.repository.ReservaRepository;
import com.visiontour.reserva.service.DisponibilidadSalidaService;
import com.visiontour.servicio.entity.Servicio;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.mock.web.MockMultipartFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaqueteServiceImplTests {

    private static final ZoneId ZONA_LIMA = ZoneId.of("America/Lima");
    // 2026-12-10 10:00:00 en America/Lima (UTC-5 -> 15:00:00Z).
    private static final Clock RELOJ_FIJO = Clock.fixed(Instant.parse("2026-12-10T15:00:00.789Z"), ZONA_LIMA);
    private static final LocalDate HOY_LIMA = LocalDate.of(2026, 12, 10);

    @Mock PaqueteRepository paqueteRepository;
    @Mock PaqueteServicioRepository paqueteServicioRepository;
    @Mock ItinerarioRepository itinerarioRepository;
    @Mock SalidaProgramadaRepository salidaProgramadaRepository;
    @Mock DestinoRepository destinoRepository;
    @Mock ProveedorServicioRepository proveedorServicioRepository;
    @Mock PaqueteImagenStorage imagenStorageService;
    @Mock DisponibilidadSalidaService disponibilidadSalidaService;
    @Mock ReservaRepository reservaRepository;
    @Mock PaqueteReservasPort reservasPort;

    PaqueteServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PaqueteServiceImpl(
                paqueteRepository,
                paqueteServicioRepository,
                itinerarioRepository,
                salidaProgramadaRepository,
                destinoRepository,
                proveedorServicioRepository,
                imagenStorageService,
                disponibilidadSalidaService,
                reservaRepository,
                RELOJ_FIJO,
                reservasPort
        );
    }

    @Test
    void creaPaquetePublicadoConRelacionesOrdenadasYCalculosDerivados() {
        Destino cusco = destino(1L, "Cusco", true);
        ProveedorServicio ps1 = asociacion(3L, 7L, "Turismo Express", true, 1L, "Transporte", true);
        ProveedorServicio ps2 = asociacion(5L, 8L, "Hotel Andino", true, 2L, "Alojamiento", true);
        var imagen = new MockMultipartFile("imagen", "portada.png", "image/png", new byte[] {1, 2, 3});

        CrearPaqueteRequest request = new CrearPaqueteRequest(
                " Machu Picchu Clásico ",
                "  Descubre el imperio inca  ",
                " Viaje completo de dos días ",
                1L,
                new BigDecimal("799.00"),
                2,
                List.of(new PaqueteServicioRequest(3L), new PaqueteServicioRequest(5L)),
                List.of(
                        new ItinerarioDiaRequest(2, "Visita guiada"),
                        new ItinerarioDiaRequest(1, "Traslado y hotel")
                ),
                List.of(new SalidaProgramadaRequest(HOY_LIMA.plusDays(2), 15))
        );

        when(destinoRepository.findById(1L)).thenReturn(Optional.of(cusco));
        when(proveedorServicioRepository.findAllById(List.of(3L, 5L))).thenReturn(List.of(ps1, ps2));
        when(imagenStorageService.guardar(imagen)).thenReturn("uuid-123.png");
        when(paqueteRepository.saveAndFlush(any(PaqueteTuristico.class))).thenAnswer(inv -> {
            PaqueteTuristico p = inv.getArgument(0);
            p.setId(10L);
            return p;
        });
        when(paqueteServicioRepository.saveAll(any())).thenAnswer(inv -> {
            List<PaqueteServicio> lista = inv.getArgument(0);
            long id = 100L;
            for (PaqueteServicio ps : lista) {
                ps.setId(id++);
            }
            return lista;
        });
        when(itinerarioRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
        when(salidaProgramadaRepository.saveAllAndFlush(any())).thenAnswer(inv -> {
            List<SalidaProgramada> lista = inv.getArgument(0);
            long id = 20L;
            for (SalidaProgramada s : lista) {
                s.setId(id++);
            }
            return lista;
        });
        when(disponibilidadSalidaService.consultar(20L, LocalDateTime.of(2026, 12, 10, 10, 0, 0)))
                .thenReturn(new DisponibilidadSalidaResponse(15, 15, true));

        PaqueteDetalleResponse response = service.crear(request, imagen);

        assertThat(response.id()).isEqualTo(10L);
        assertThat(response.estado()).isEqualTo(EstadoPaquete.PUBLICADO);
        assertThat(response.duracionDias()).isEqualTo(2);
        assertThat(response.duracionNoches()).isEqualTo(1);
        assertThat(response.fechaCreacion()).isEqualTo(LocalDateTime.of(2026, 12, 10, 10, 0, 0));
        assertThat(response.imagenPrincipal()).isEqualTo("/api/paquetes/10/imagen");
        assertThat(response.itinerario()).extracting("numeroDia").containsExactly(1, 2);
        assertThat(response.salidas()).hasSize(1);
        assertThat(response.salidas().get(0).fechaSalida()).isEqualTo(LocalDate.of(2026, 12, 12));
        assertThat(response.salidas().get(0).fechaRetorno()).isEqualTo(LocalDate.of(2026, 12, 13));
        assertThat(response.salidas().get(0).estado()).isEqualTo(EstadoSalida.DISPONIBLE);
        assertThat(response.salidas().get(0).permiteReservar()).isTrue();
    }

    @Test
    void crearRechazaDestinoInexistenteOInactivoSinGuardarImagen() {
        var imagen = new MockMultipartFile("imagen", "portada.png", "image/png", new byte[] {1});
        CrearPaqueteRequest request = requestValido(HOY_LIMA.plusDays(2));

        when(destinoRepository.findById(1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.crear(request, imagen))
                .isInstanceOf(RecursoNoEncontradoException.class);

        when(destinoRepository.findById(1L)).thenReturn(Optional.of(destino(1L, "Cusco", false)));
        assertThatThrownBy(() -> service.crear(request, imagen))
                .isInstanceOf(ConflictoNegocioException.class);

        verifyNoInteractions(imagenStorageService);
        verify(paqueteRepository, never()).saveAndFlush(any());
    }

    @Test
    void crearRechazaAsociacionInexistenteInactivaORepetida() {
        var imagen = new MockMultipartFile("imagen", "portada.png", "image/png", new byte[] {1});
        when(destinoRepository.findById(1L)).thenReturn(Optional.of(destino(1L, "Cusco", true)));

        CrearPaqueteRequest duplicados = new CrearPaqueteRequest(
                "Tour", null, "Desc", 1L, new BigDecimal("100.00"), 1,
                List.of(new PaqueteServicioRequest(3L), new PaqueteServicioRequest(3L)),
                List.of(new ItinerarioDiaRequest(1, "Día 1")),
                List.of(new SalidaProgramadaRequest(HOY_LIMA.plusDays(2), 10))
        );
        assertThatThrownBy(() -> service.crear(duplicados, imagen))
                .isInstanceOf(ConflictoNegocioException.class);

        CrearPaqueteRequest valido = requestValido(HOY_LIMA.plusDays(2));
        when(proveedorServicioRepository.findAllById(List.of(3L))).thenReturn(List.of());
        assertThatThrownBy(() -> service.crear(valido, imagen))
                .isInstanceOf(RecursoNoEncontradoException.class);

        ProveedorServicio provInactivo = asociacion(3L, 7L, "Prov", false, 1L, "Guia", true);
        when(proveedorServicioRepository.findAllById(List.of(3L))).thenReturn(List.of(provInactivo));
        assertThatThrownBy(() -> service.crear(valido, imagen))
                .isInstanceOf(ConflictoNegocioException.class);

        ProveedorServicio servInactivo = asociacion(3L, 7L, "Prov", true, 1L, "Guia", false);
        when(proveedorServicioRepository.findAllById(List.of(3L))).thenReturn(List.of(servInactivo));
        assertThatThrownBy(() -> service.crear(valido, imagen))
                .isInstanceOf(ConflictoNegocioException.class);

        verifyNoInteractions(imagenStorageService);
    }

    @Test
    void crearRechazaItinerarioIncompletoHuecosODuplicados() {
        var imagen = new MockMultipartFile("imagen", "portada.png", "image/png", new byte[] {1});
        when(destinoRepository.findById(1L)).thenReturn(Optional.of(destino(1L, "Cusco", true)));
        when(proveedorServicioRepository.findAllById(List.of(3L)))
                .thenReturn(List.of(asociacion(3L, 7L, "Prov", true, 1L, "Guia", true)));

        CrearPaqueteRequest conHueco = new CrearPaqueteRequest(
                "Tour", null, "Desc", 1L, new BigDecimal("100.00"), 2,
                List.of(new PaqueteServicioRequest(3L)),
                List.of(new ItinerarioDiaRequest(1, "Día 1"), new ItinerarioDiaRequest(3, "Día 3")),
                List.of(new SalidaProgramadaRequest(HOY_LIMA.plusDays(2), 10))
        );
        assertThatThrownBy(() -> service.crear(conHueco, imagen))
                .isInstanceOf(SolicitudInvalidaException.class);

        CrearPaqueteRequest conDiaDuplicado = new CrearPaqueteRequest(
                "Tour", null, "Desc", 1L, new BigDecimal("100.00"), 2,
                List.of(new PaqueteServicioRequest(3L)),
                List.of(new ItinerarioDiaRequest(1, "Día 1"), new ItinerarioDiaRequest(1, "Otro")),
                List.of(new SalidaProgramadaRequest(HOY_LIMA.plusDays(2), 10))
        );
        assertThatThrownBy(() -> service.crear(conDiaDuplicado, imagen))
                .isInstanceOf(SolicitudInvalidaException.class);

        CrearPaqueteRequest textoBlanco = new CrearPaqueteRequest(
                "Tour", null, "Desc", 1L, new BigDecimal("100.00"), 1,
                List.of(new PaqueteServicioRequest(3L)),
                List.of(new ItinerarioDiaRequest(1, "   ")),
                List.of(new SalidaProgramadaRequest(HOY_LIMA.plusDays(2), 10))
        );
        assertThatThrownBy(() -> service.crear(textoBlanco, imagen))
                .isInstanceOf(SolicitudInvalidaException.class);
    }

    @Test
    void crearRechazaSalidaHoyMasUnoYFechasRepetidas() {
        var imagen = new MockMultipartFile("imagen", "portada.png", "image/png", new byte[] {1});
        when(destinoRepository.findById(1L)).thenReturn(Optional.of(destino(1L, "Cusco", true)));
        when(proveedorServicioRepository.findAllById(List.of(3L)))
                .thenReturn(List.of(asociacion(3L, 7L, "Prov", true, 1L, "Guia", true)));

        CrearPaqueteRequest hoyMasUno = requestValido(HOY_LIMA.plusDays(1));
        assertThatThrownBy(() -> service.crear(hoyMasUno, imagen))
                .isInstanceOf(SolicitudInvalidaException.class);

        CrearPaqueteRequest repetidas = new CrearPaqueteRequest(
                "Tour", null, "Desc", 1L, new BigDecimal("100.00"), 1,
                List.of(new PaqueteServicioRequest(3L)),
                List.of(new ItinerarioDiaRequest(1, "Día 1")),
                List.of(
                        new SalidaProgramadaRequest(HOY_LIMA.plusDays(2), 10),
                        new SalidaProgramadaRequest(HOY_LIMA.plusDays(2), 15)
                )
        );
        assertThatThrownBy(() -> service.crear(repetidas, imagen))
                .isInstanceOf(ConflictoNegocioException.class);
    }

    @Test
    void listarYListarPublicadosNormalizanPaginacionYValidanFiltros() {
        PaqueteTuristico paquete = paquete(10L, "Cusco", EstadoPaquete.PUBLICADO, 3);
        when(paqueteRepository.findAll(ArgumentMatchers.<Specification<PaqueteTuristico>>any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(paquete)));

        PaquetesPaginaResponse paginaAdmin = service.listar(new PaqueteFiltroRequest("cusco", 1L, null, null, null));
        assertThat(paginaAdmin.content()).hasSize(1);
        assertThat(paginaAdmin.content().get(0).duracionNoches()).isEqualTo(2);

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(paqueteRepository).findAll(ArgumentMatchers.<Specification<PaqueteTuristico>>any(), pageableCaptor.capture());
        Pageable usado = pageableCaptor.getValue();
        assertThat(usado.getPageNumber()).isEqualTo(0);
        assertThat(usado.getPageSize()).isEqualTo(10);
        assertThat(usado.getSort().getOrderFor("fechaCreacion").getDirection()).isEqualTo(Sort.Direction.DESC);
        assertThat(usado.getSort().getOrderFor("id").getDirection()).isEqualTo(Sort.Direction.DESC);

        assertThatThrownBy(() -> service.listar(new PaqueteFiltroRequest(null, -1L, null, 0, 10)))
                .isInstanceOf(SolicitudInvalidaException.class);
        assertThatThrownBy(() -> service.listarPublicados(new PaquetePublicoFiltroRequest(
                null, null, new BigDecimal("500.00"), new BigDecimal("200.00"), 0, 10)))
                .isInstanceOf(SolicitudInvalidaException.class);
        assertThatThrownBy(() -> service.listarPublicados(new PaquetePublicoFiltroRequest(
                null, null, new BigDecimal("-1.00"), null, 0, 10)))
                .isInstanceOf(SolicitudInvalidaException.class);
        assertThatThrownBy(() -> service.listarPublicados(new PaquetePublicoFiltroRequest(
                null, null, new BigDecimal("10.123"), null, 0, 10)))
                .isInstanceOf(SolicitudInvalidaException.class);
    }

    @Test
    void obtenerDetallePublicadoDeduplicaServiciosPorIdYSoloIncluyeSalidasFuturasDisponibles() {
        PaqueteTuristico paquete = paquete(10L, "Cusco", EstadoPaquete.PUBLICADO, 3);
        ProveedorServicio ps1 = asociacion(3L, 7L, "Trans A", true, 2L, "Alojamiento", true);
        ProveedorServicio ps2 = asociacion(4L, 8L, "Trans B", true, 1L, "Transporte", true);
        ProveedorServicio ps3 = asociacion(5L, 9L, "Trans C", true, 1L, "Transporte", true);

        PaqueteServicio rel1 = paqueteServicio(1L, paquete, ps1);
        PaqueteServicio rel2 = paqueteServicio(2L, paquete, ps2);
        PaqueteServicio rel3 = paqueteServicio(3L, paquete, ps3);

        SalidaProgramada salidaAgotada = salida(20L, paquete, HOY_LIMA.plusDays(3), 10, EstadoSalida.DISPONIBLE);
        SalidaProgramada salidaCerrada = salida(21L, paquete, HOY_LIMA.plusDays(1), 10, EstadoSalida.DISPONIBLE);

        when(paqueteRepository.findByIdAndEstadoConDestino(10L, EstadoPaquete.PUBLICADO))
                .thenReturn(Optional.of(paquete));
        when(paqueteServicioRepository.findByPaqueteIdConDetalle(10L)).thenReturn(List.of(rel1, rel2, rel3));
        when(itinerarioRepository.findByPaqueteIdOrderByNumeroDiaAsc(10L)).thenReturn(List.of(
                itinerario(1, "Día 1"), itinerario(2, "Día 2"), itinerario(3, "Día 3")
        ));
        when(salidaProgramadaRepository.findByPaqueteIdAndEstadoAndFechaSalidaAfterOrderByFechaSalidaAsc(
                10L, EstadoSalida.DISPONIBLE, HOY_LIMA))
                .thenReturn(List.of(salidaCerrada, salidaAgotada));

        LocalDateTime ahora = LocalDateTime.of(2026, 12, 10, 10, 0, 0);
        when(disponibilidadSalidaService.consultar(21L, ahora))
                .thenReturn(new DisponibilidadSalidaResponse(10, 4, false));
        when(disponibilidadSalidaService.consultar(20L, ahora))
                .thenReturn(new DisponibilidadSalidaResponse(10, 0, false));

        PaqueteDetallePublicoResponse detalle = service.obtenerDetallePublicado(10L);

        assertThat(detalle.duracionNoches()).isEqualTo(2);
        assertThat(detalle.servicios()).extracting("id").containsExactly(1L, 2L);
        assertThat(detalle.salidas()).hasSize(2);
        assertThat(detalle.salidas().get(0).id()).isEqualTo(21L);
        assertThat(detalle.salidas().get(0).permiteReservar()).isFalse();
        assertThat(detalle.salidas().get(0).cuposDisponibles()).isEqualTo(4);
        assertThat(detalle.salidas().get(1).id()).isEqualTo(20L);
        assertThat(detalle.salidas().get(1).cuposDisponibles()).isEqualTo(0);
    }

    @Test
    void cambiarEstadoUsaLockYPermiteTransicionesPublicadoInactivoValidandoDestino() {
        PaqueteTuristico paquete = paquete(10L, "Cusco", EstadoPaquete.PUBLICADO, 2);
        when(paqueteRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(paquete));
        when(paqueteRepository.saveAndFlush(paquete)).thenReturn(paquete);
        when(paqueteServicioRepository.findByPaqueteIdConDetalle(10L)).thenReturn(List.of());
        when(itinerarioRepository.findByPaqueteIdOrderByNumeroDiaAsc(10L)).thenReturn(List.of());
        when(salidaProgramadaRepository.findByPaqueteIdOrderByFechaSalidaAsc(10L)).thenReturn(List.of());

        // PUBLICADO -> INACTIVO permitido
        PaqueteDetalleResponse desactivado = service.cambiarEstado(10L, new CambiarEstadoPaqueteRequest(EstadoPaquete.INACTIVO));
        assertThat(desactivado.estado()).isEqualTo(EstadoPaquete.INACTIVO);

        // Repetir INACTIVO o pasar a BORRADOR -> 409
        assertThatThrownBy(() -> service.cambiarEstado(10L, new CambiarEstadoPaqueteRequest(EstadoPaquete.INACTIVO)))
                .isInstanceOf(ConflictoNegocioException.class);
        assertThatThrownBy(() -> service.cambiarEstado(10L, new CambiarEstadoPaqueteRequest(EstadoPaquete.BORRADOR)))
                .isInstanceOf(ConflictoNegocioException.class);

        // INACTIVO -> PUBLICADO rechazado si el destino está inactivo
        paquete.getDestino().setEstado(false);
        assertThatThrownBy(() -> service.cambiarEstado(10L, new CambiarEstadoPaqueteRequest(EstadoPaquete.PUBLICADO)))
                .isInstanceOf(ConflictoNegocioException.class)
                .hasMessageContaining("destino");

        // INACTIVO -> PUBLICADO permitido cuando el destino está activo
        paquete.getDestino().setEstado(true);
        PaqueteDetalleResponse reactivado = service.cambiarEstado(10L, new CambiarEstadoPaqueteRequest(EstadoPaquete.PUBLICADO));
        assertThat(reactivado.estado()).isEqualTo(EstadoPaquete.PUBLICADO);

        // Repetir PUBLICADO -> 409
        assertThatThrownBy(() -> service.cambiarEstado(10L, new CambiarEstadoPaqueteRequest(EstadoPaquete.PUBLICADO)))
                .isInstanceOf(ConflictoNegocioException.class);
    }

    @Test
    void agregarSalidaValidaLockEstadoPlazoYUnicidad() {
        PaqueteTuristico publicado = paquete(10L, "Cusco", EstadoPaquete.PUBLICADO, 3);
        when(paqueteRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(publicado));

        // Hoy+1 rechazado con 400
        assertThatThrownBy(() -> service.agregarSalida(10L, new SalidaProgramadaRequest(HOY_LIMA.plusDays(1), 10)))
                .isInstanceOf(SolicitudInvalidaException.class);

        // Fecha duplicada rechazada con 409
        LocalDate fechaValida = HOY_LIMA.plusDays(2);
        when(salidaProgramadaRepository.existsByPaqueteIdAndFechaSalida(10L, fechaValida)).thenReturn(true);
        assertThatThrownBy(() -> service.agregarSalida(10L, new SalidaProgramadaRequest(fechaValida, 10)))
                .isInstanceOf(ConflictoNegocioException.class);

        // Fecha válida hoy+2 aceptada
        when(salidaProgramadaRepository.existsByPaqueteIdAndFechaSalida(10L, fechaValida)).thenReturn(false);
        when(salidaProgramadaRepository.saveAndFlush(any(SalidaProgramada.class))).thenAnswer(inv -> {
            SalidaProgramada s = inv.getArgument(0);
            s.setId(55L);
            return s;
        });
        LocalDateTime ahora = LocalDateTime.of(2026, 12, 10, 10, 0, 0);
        when(disponibilidadSalidaService.consultar(55L, ahora))
                .thenReturn(new DisponibilidadSalidaResponse(20, 20, true));

        SalidaProgramadaResponse salidaResp = service.agregarSalida(10L, new SalidaProgramadaRequest(fechaValida, 20));
        assertThat(salidaResp.id()).isEqualTo(55L);
        assertThat(salidaResp.fechaRetorno()).isEqualTo(fechaValida.plusDays(2));
        assertThat(salidaResp.permiteReservar()).isTrue();

        // Paquete inactivo -> 409
        publicado.setEstado(EstadoPaquete.INACTIVO);
        assertThatThrownBy(() -> service.agregarSalida(10L, new SalidaProgramadaRequest(fechaValida, 20)))
                .isInstanceOf(ConflictoNegocioException.class);
    }

    @Test
    void obtenerImagenControlaVisibilidadSegunEstadoYRolAdmin() {
        PaqueteTuristico publicado = paquete(10L, "Cusco", EstadoPaquete.PUBLICADO, 2);
        PaqueteTuristico inactivo = paquete(11L, "Arequipa", EstadoPaquete.INACTIVO, 2);
        PaqueteImagenResponse imgResp = new PaqueteImagenResponse(new ByteArrayResource(new byte[] {1}), "image/png");

        when(paqueteRepository.findById(10L)).thenReturn(Optional.of(publicado));
        when(paqueteRepository.findById(11L)).thenReturn(Optional.of(inactivo));
        lenient().when(imagenStorageService.cargar(any())).thenReturn(imgResp);

        assertThat(service.obtenerImagen(10L, false)).isEqualTo(imgResp);
        assertThat(service.obtenerImagen(11L, true)).isEqualTo(imgResp);
        assertThatThrownBy(() -> service.obtenerImagen(11L, false))
                .isInstanceOf(RecursoNoEncontradoException.class);

        // Cliente con reserva previa en paquete INACTIVO puede ver la imagen; otro cliente sin reserva recibe 404.
        when(reservaRepository.existsByClienteIdAndSalidaPaqueteId(7L, 11L)).thenReturn(true);
        when(reservaRepository.existsByClienteIdAndSalidaPaqueteId(8L, 11L)).thenReturn(false);

        assertThat(service.obtenerImagen(11L, 7L, false)).isEqualTo(imgResp);
        assertThatThrownBy(() -> service.obtenerImagen(11L, 8L, false))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void listaAsociacionesActivasParaWizard() {
        ProveedorServicio ps = asociacion(3L, 7L, "Turismo Express", true, 1L, "Transporte", true);
        when(proveedorServicioRepository.findActivasConProveedorYServicio()).thenReturn(List.of(ps));

        List<ProveedorServicioDisponibleResponse> lista = service.listarProveedoresServiciosActivos();
        assertThat(lista).containsExactly(new ProveedorServicioDisponibleResponse(
                3L, 7L, "Turismo Express", 1L, "Transporte"));
    }

    @Test
    void editarInactivoConDestinoInactivoReemplazaImagenSinReactivar() {
        var paquete = paquete(9L, "Cusco", EstadoPaquete.INACTIVO, 1);
        paquete.setDestino(destino(1L, "Cusco", false));
        var nuevo = asociacion(3L, 4L, "Viajes", true, 5L, "Bus", true);
        var imagen = new MockMultipartFile("imagen", "foto.png", "image/png", new byte[]{1});
        when(paqueteRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(paquete));
        when(proveedorServicioRepository.findAllById(List.of(3L))).thenReturn(List.of(nuevo));
        when(imagenStorageService.guardar(imagen)).thenReturn("nueva.png");
        var detalle = service.actualizar(9L, edicionValida(), imagen);
        assertThat(detalle.estado()).isEqualTo(EstadoPaquete.INACTIVO);
        assertThat(detalle.destinoId()).isEqualTo(1L);
        assertThat(paquete.getImagenPrincipal()).isEqualTo("nueva.png");
        verify(imagenStorageService).programarEliminacionTrasCommit("img-9.png");
        verify(paqueteServicioRepository).save(any(PaqueteServicio.class));
    }

    @Test
    void rechazaNuevaAsociacionInactivaAntesDeGuardarImagen() {
        var paquete = paquete(9L, "Cusco", EstadoPaquete.PUBLICADO, 1);
        when(paqueteRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(paquete));
        when(proveedorServicioRepository.findAllById(List.of(3L)))
                .thenReturn(List.of(asociacion(3L, 4L, "Viajes", true, 5L, "Bus", false)));
        assertThatThrownBy(() -> service.actualizar(9L, edicionValida(), null))
                .isInstanceOf(ConflictoNegocioException.class);
        verifyNoInteractions(imagenStorageService);
    }

    @Test
    void bloqueaCambioDeDuracionAntesDeGuardarImagen() {
        var paquete = paquete(9L, "Cusco", EstadoPaquete.PUBLICADO, 2);
        var imagen = new MockMultipartFile("imagen", "foto.png", "image/png", new byte[]{1});
        when(paqueteRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(paquete));
        when(reservasPort.tieneReservas(9L)).thenReturn(true);
        assertThatThrownBy(() -> service.actualizar(9L, edicionValida(), imagen))
                .isInstanceOf(ConflictoNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "DURACION_NO_MODIFICABLE_CON_RESERVAS");
        verifyNoInteractions(imagenStorageService);
    }

    private ActualizarPaqueteRequest edicionValida() {
        return new ActualizarPaqueteRequest("Tour", null, "Visita", new BigDecimal("420.00"), 1,
                List.of(new PaqueteServicioRequest(3L)), List.of(new ItinerarioDiaRequest(1, "Recorrido")));
    }

    private CrearPaqueteRequest requestValido(LocalDate fechaSalida) {
        return new CrearPaqueteRequest(
                "Tour Cusco", null, "Descripción", 1L, new BigDecimal("250.00"), 1,
                List.of(new PaqueteServicioRequest(3L)),
                List.of(new ItinerarioDiaRequest(1, "Día 1")),
                List.of(new SalidaProgramadaRequest(fechaSalida, 10))
        );
    }

    private Destino destino(Long id, String nombre, boolean activo) {
        return Destino.builder()
                .idDestino(id)
                .nombre(nombre)
                .ubicacion("Perú")
                .subtitulo("Sub")
                .descripcion("Desc")
                .estado(activo)
                .build();
    }

    private ProveedorServicio asociacion(
            Long id, Long provId, String provNombre, boolean provActivo,
            Long servId, String servNombre, boolean servActivo) {
        Proveedor prov = new Proveedor();
        prov.setIdProveedor(provId);
        prov.setNombre(provNombre);
        prov.setEstado(provActivo);

        Servicio serv = Servicio.builder()
                .idServicio(servId)
                .nombre(servNombre)
                .estado(servActivo)
                .build();

        ProveedorServicio ps = new ProveedorServicio();
        ps.setId(id);
        ps.setProveedor(prov);
        ps.setServicio(serv);
        return ps;
    }

    private PaqueteTuristico paquete(Long id, String destinoNombre, EstadoPaquete estado, int dias) {
        PaqueteTuristico p = new PaqueteTuristico();
        p.setId(id);
        p.setDestino(destino(1L, destinoNombre, true));
        p.setNombre("Paquete " + id);
        p.setSubtitulo("Sub");
        p.setDescripcion("Desc");
        p.setPrecio(new BigDecimal("500.00"));
        p.setDuracionDias(dias);
        p.setImagenPrincipal("img-" + id + ".png");
        p.setEstado(estado);
        p.setFechaCreacion(LocalDateTime.of(2026, 12, 10, 10, 0, 0));
        return p;
    }

    private PaqueteServicio paqueteServicio(Long id, PaqueteTuristico paquete, ProveedorServicio ps) {
        PaqueteServicio rel = new PaqueteServicio();
        rel.setId(id);
        rel.setPaquete(paquete);
        rel.setProveedorServicio(ps);
        return rel;
    }

    private ItinerarioDia itinerario(int dia, String desc) {
        ItinerarioDia item = new ItinerarioDia();
        item.setNumeroDia(dia);
        item.setDescripcion(desc);
        return item;
    }

    private SalidaProgramada salida(Long id, PaqueteTuristico paquete, LocalDate fecha, int cupos, EstadoSalida estado) {
        SalidaProgramada s = new SalidaProgramada();
        s.setId(id);
        s.setPaquete(paquete);
        s.setFechaSalida(fecha);
        s.setCuposTotales(cupos);
        s.setEstado(estado);
        return s;
    }
}
