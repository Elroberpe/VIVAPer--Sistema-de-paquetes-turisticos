package com.visiontour.reserva.service;

import com.visiontour.common.exception.AccesoDenegadoNegocioException;
import com.visiontour.common.exception.RecursoNoEncontradoException;
import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.pago.dto.PagoHistorialResponse;
import com.visiontour.pago.dto.PagoResumenResponse;
import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.pago.service.PagoService;
import com.visiontour.paquete.dto.ItinerarioDiaResponse;
import com.visiontour.paquete.dto.ServicioIncluidoResponse;
import com.visiontour.paquete.entity.PaqueteServicio;
import com.visiontour.paquete.repository.ItinerarioRepository;
import com.visiontour.paquete.repository.PaqueteServicioRepository;
import com.visiontour.reserva.dto.DetalleAdministrativoResponse;
import com.visiontour.reserva.dto.IndicadoresReserva;
import com.visiontour.reserva.dto.ReservaDecisionResponse;
import com.visiontour.reserva.dto.ReservaDetalleResponse;
import com.visiontour.reserva.dto.ReservaResumenResponse;
import com.visiontour.reserva.dto.ReservasPaginaResponse;
import com.visiontour.reserva.entity.Reserva;
import com.visiontour.reserva.entity.ReservaDecision;
import com.visiontour.reserva.enums.AccionReserva;
import com.visiontour.reserva.enums.EstadoReserva;
import com.visiontour.reserva.enums.ResultadoCierre;
import com.visiontour.reserva.port.DevolucionAperturaPort;
import com.visiontour.reserva.repository.ReservaDecisionRepository;
import com.visiontour.reserva.repository.ReservaRepository;
import com.visiontour.devolucion.enums.EstadoDevolucion;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import com.visiontour.devolucion.service.DevolucionService;

/**
 * Servicio de consulta compuesta de reservas e indicadores en memoria (plazo efectivo, retención y reenvío).
 */
@Service
public class ReservaConsultaService {

    private static final String MOTIVO_PUBLICO_CANCELADA =
            "No se verificó ningún abono correspondiente a la reserva";

    private final ReservaService reservaService;
    private final PagoService pagoService;
    private final ReservaRepository reservaRepository;
    private final ReservaDecisionRepository reservaDecisionRepository;
    private final PaqueteServicioRepository paqueteServicioRepository;
    private final ItinerarioRepository itinerarioRepository;
    private final Clock clock;
    private final DevolucionService devolucionService;
    private final Optional<DevolucionAperturaPort> devolucionAperturaPort;

    // Constructor compatible con pruebas existentes que solo inyectan DevolucionService.
    public ReservaConsultaService(
            ReservaService reservaService,
            PagoService pagoService,
            ReservaRepository reservaRepository,
            ReservaDecisionRepository reservaDecisionRepository,
            PaqueteServicioRepository paqueteServicioRepository,
            ItinerarioRepository itinerarioRepository,
            Clock clock,
            DevolucionService devolucionService) {
        this(reservaService, pagoService, reservaRepository, reservaDecisionRepository,
                paqueteServicioRepository, itinerarioRepository, clock, devolucionService, Optional.empty());
    }

    @Autowired
    public ReservaConsultaService(
            ReservaService reservaService,
            PagoService pagoService,
            ReservaRepository reservaRepository,
            ReservaDecisionRepository reservaDecisionRepository,
            PaqueteServicioRepository paqueteServicioRepository,
            ItinerarioRepository itinerarioRepository,
            Clock clock,
            DevolucionService devolucionService,
            Optional<DevolucionAperturaPort> devolucionAperturaPort) {
        this.reservaService = reservaService;
        this.pagoService = pagoService;
        this.reservaRepository = reservaRepository;
        this.reservaDecisionRepository = reservaDecisionRepository;
        this.paqueteServicioRepository = paqueteServicioRepository;
        this.itinerarioRepository = itinerarioRepository;
        this.clock = clock;
        this.devolucionService = devolucionService;
        this.devolucionAperturaPort = devolucionAperturaPort == null ? Optional.empty() : devolucionAperturaPort;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ReservaDetalleResponse obtenerDetalle(Long reservaId, Long actorId, boolean esAdmin) {
        if (actorId == null) {
            throw new AccesoDenegadoNegocioException("Se requiere un usuario autenticado para consultar la reserva.");
        }
        reservaService.verificarAcceso(reservaId, actorId, esAdmin);
        Reserva reserva = reservaRepository.findById(reservaId)
                .orElseThrow(() -> new RecursoNoEncontradoException("La reserva no existe."));
        LocalDateTime ahora = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
        return construirDetalle(reserva, actorId, esAdmin, ahora);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ReservasPaginaResponse listarPropias(Long clienteId, int page, int size) {
        if (clienteId == null) {
            throw new AccesoDenegadoNegocioException("Se requiere un cliente autenticado.");
        }
        validarPaginacion(page, size);
        Page<Reserva> pagina = reservaRepository.findByClienteIdOrderByFechaReservaDescIdDesc(
                clienteId, PageRequest.of(page, size));
        return construirPagina(pagina, clienteId, false);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ReservasPaginaResponse listarAdministracion(
            Long adminId,
            EstadoReserva estado,
            EstadoDevolucion estadoDevolucion,
            int page,
            int size
    ) {
        if (adminId == null) {
            throw new AccesoDenegadoNegocioException(
                    "Se requiere un administrador autenticado."
            );
        }

        validarPaginacion(page, size);

        PageRequest pageable = PageRequest.of(page, size);

        Page<Reserva> pagina = reservaRepository
                .findAdministracionFiltrado(
                        estado, estadoDevolucion, pageable
                );

        return construirPagina(pagina, adminId, true);
    }

    // Reutiliza la transacción abierta por el coordinador o por ReservaRetencionService.
    public ReservaDetalleResponse construirDetalle(Reserva r, Long actorId, boolean esAdmin, LocalDateTime ahora) {
        Objects.requireNonNull(r, "La reserva es obligatoria.");
        Objects.requireNonNull(ahora, "La fecha y hora actual es obligatoria.");

        PagoResumenResponse pago = pagoService.obtenerResumen(r.getId());
        if (pago == null) {
            throw new IllegalStateException("Inconsistencia interna: la reserva " + r.getId() + " no tiene pago asociado.");
        }

        IndicadoresReserva indicadores = calcularIndicadores(r, pago, actorId, esAdmin, ahora);
        ResultadoCierre resultadoCierre = resolverResultadoCierre(r, pago);
        // Solo mostramos el motivo fijo sin abono cuando la cancelación fue SIN_ABONO.
        String motivoObservacion = switch (r.getEstado()) {
            case CANCELADA -> resultadoCierre == ResultadoCierre.SIN_ABONO ? MOTIVO_PUBLICO_CANCELADA : null;
            default -> pago.motivoObservacion();
        };

        DetalleAdministrativoResponse detalleAdmin = esAdmin
                ? construirDetalleAdministrativo(r, indicadores.requiereRevisionManual())
                : null;

        var paquete = r.getSalida().getPaquete();
        var destino = paquete.getDestino();
        String paqueteImagen = construirUrlImagenPaquete(paquete.getId());
        String destinoNombre = destino == null ? null : destino.getNombre();
        String destinoUbicacion = destino == null ? null : destino.getUbicacion();
        int duracionDias = paquete.getDuracionDias();
        int duracionNoches = Math.max(0, duracionDias - 1);
        LocalDate fechaSalida = r.getSalida().getFechaSalida();
        LocalDate fechaRetorno = fechaSalida.plusDays(Math.max(0L, duracionDias - 1L));

        // Reutiliza los repositorios de Paquetes para devolver servicios deduplicados (sin proveedores) e itinerario.
        List<ServicioIncluidoResponse> servicios = obtenerServiciosIncluidos(paquete.getId());
        List<ItinerarioDiaResponse> itinerario = obtenerItinerario(paquete.getId());

        return new ReservaDetalleResponse(
                r.getId(),
                paquete.getNombre(),
                paquete.getSubtitulo(),
                paqueteImagen,
                destinoNombre,
                destinoUbicacion,
                duracionDias,
                duracionNoches,
                fechaSalida,
                fechaRetorno,
                r.getCantidadPersonas(),
                r.getPrecioTotal(),
                r.getEstado(),
                pago.estadoPago(),
                r.getFechaReserva(),
                indicadores.requiereRevisionManual(),
                r.getSalida().getId(),
                r.getPrecioUnitario(),
                pago.metodoPago(),
                pago.numeroVersion(),
                pago.fechaEnvio(),
                indicadores.fechaVencimientoCorreccion(),
                indicadores.reenvioUtilizado(),
                motivoObservacion,
                indicadores.permiteReenvio(),
                resultadoCierre,
                servicios,
                itinerario,
                detalleAdmin,
                esAdmin ? null : devolucionService.obtenerResumenParaCliente(r.getId())
        );
    }

    public IndicadoresReserva calcularIndicadores(Reserva r, PagoResumenResponse pago,
                                                  Long actorId, boolean esAdmin, LocalDateTime ahora) {
        Objects.requireNonNull(r, "La reserva es obligatoria.");
        Objects.requireNonNull(ahora, "La fecha y hora actual es obligatoria.");

        if (r.getEstado() != EstadoReserva.PENDIENTE && r.getEstado() != EstadoReserva.OBSERVADA) {
            return new IndicadoresReserva(null, r.isReenvioUtilizado(), false, false);
        }

        LocalDateTime limiteSalida = r.getSalida().getFechaSalida().atStartOfDay();
        LocalDateTime plazo24h = r.getFechaVencimientoCorreccion();

        // Si el plazo ordinario de 24 h venció antes de la salida sin retención, no se expone plazo ni retención.
        boolean vencidaOrdinaria = r.getEstado() == EstadoReserva.OBSERVADA
                && !r.isRequiereRevisionManual()
                && plazo24h != null
                && plazo24h.isBefore(limiteSalida)
                && !ahora.isBefore(plazo24h);
        if (vencidaOrdinaria) {
            return new IndicadoresReserva(null, r.isReenvioUtilizado(), false, false);
        }

        boolean requiereRevisionManual = r.isRequiereRevisionManual() || !ahora.isBefore(limiteSalida);

        LocalDateTime limiteEfectivoVigente = null;
        if (r.getEstado() == EstadoReserva.OBSERVADA && !r.isReenvioUtilizado() && plazo24h != null) {
            LocalDateTime limiteEfectivo = plazo24h.isBefore(limiteSalida) ? plazo24h : limiteSalida;
            if (ahora.isBefore(limiteEfectivo)) {
                limiteEfectivoVigente = limiteEfectivo;
            }
        }

        boolean esPropietario = !esAdmin && actorId != null && r.getCliente().getId().equals(actorId);
        boolean permiteReenvio = esPropietario
                && r.getEstado() == EstadoReserva.OBSERVADA
                && pago != null
                && pago.estadoPago() == EstadoPago.RECHAZADO
                && pago.numeroVersion() == 1
                && !r.isReenvioUtilizado()
                && limiteEfectivoVigente != null;

        return new IndicadoresReserva(
                limiteEfectivoVigente,
                r.isReenvioUtilizado(),
                requiereRevisionManual,
                permiteReenvio
        );
    }

    private ReservasPaginaResponse construirPagina(Page<Reserva> pagina, Long actorId, boolean esAdmin) {
        List<Reserva> reservas = pagina.getContent();
        if (reservas.isEmpty()) {
            return new ReservasPaginaResponse(List.of(), pagina.getNumber(), pagina.getSize(),
                    pagina.getTotalElements(), pagina.getTotalPages());
        }

        List<Long> ids = reservas.stream().map(Reserva::getId).toList();
        Map<Long, PagoResumenResponse> pagosPorReserva = pagoService.obtenerResumenes(ids);
        Map<Long, EstadoDevolucion> devolucionesPorReserva = devolucionService.obtenerEstadosPorReservaIds(ids);
        LocalDateTime ahora = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);

        List<ReservaResumenResponse> contenido = reservas.stream()
                .map(r -> {
                    PagoResumenResponse pago = pagosPorReserva.get(r.getId());
                    if (pago == null) {
                        throw new IllegalStateException(
                                "Inconsistencia interna: la reserva " + r.getId() + " no tiene pago asociado.");
                    }
                    IndicadoresReserva indicadores = calcularIndicadores(r, pago, actorId, esAdmin, ahora);
                    var paquete = r.getSalida().getPaquete();
                    var destino = paquete.getDestino();
                    return new ReservaResumenResponse(
                            r.getId(),
                            paquete.getNombre(),
                            construirUrlImagenPaquete(paquete.getId()),
                            destino == null ? null : destino.getNombre(),
                            destino == null ? null : destino.getUbicacion(),
                            r.getSalida().getFechaSalida(),
                            r.getCantidadPersonas(),
                            r.getPrecioTotal(),
                            r.getEstado(),
                            pago.estadoPago(),
                            r.getFechaReserva(),
                            indicadores.requiereRevisionManual(),
                            esAdmin || devolucionesPorReserva.get(r.getId())
                                    == EstadoDevolucion.COMPLETADA
                                    ? devolucionesPorReserva.get(r.getId())
                                    : null
                    );
                })
                .toList();

        return new ReservasPaginaResponse(
                contenido,
                pagina.getNumber(),
                pagina.getSize(),
                pagina.getTotalElements(),
                pagina.getTotalPages()
        );
    }

    private DetalleAdministrativoResponse construirDetalleAdministrativo(Reserva r, boolean retencionEfectiva) {
        List<ReservaDecisionResponse> decisiones = reservaDecisionRepository
                .findByReservaIdOrderByFechaAscIdAsc(r.getId())
                .stream()
                .map(d -> new ReservaDecisionResponse(d.getAccion(), d.getActorId(), d.getMotivo(), d.getFecha()))
                .toList();

        PagoHistorialResponse historialPago = pagoService.obtenerHistorial(r.getId());

        String motivoRetencion = null;
        if (retencionEfectiva) {
            motivoRetencion = reservaDecisionRepository
                    .findFirstByReservaIdAndAccionOrderByFechaDescIdDesc(r.getId(), AccionReserva.RETENCION)
                    .map(ReservaDecision::getMotivo)
                    .orElseGet(() -> r.getEstado() == EstadoReserva.PENDIENTE
                            ? "Reserva pendiente al alcanzar la fecha de salida"
                            : "Corrección interrumpida por llegada de la fecha de salida");
        }

        Long clienteId = r.getCliente() == null ? null : r.getCliente().getId();
        return new DetalleAdministrativoResponse(
                clienteId,
                motivoRetencion,
                decisiones,
                historialPago,
                devolucionService.obtenerDetalleAdmin(r.getId())
        );
    }

    private ResultadoCierre resolverResultadoCierre(Reserva reserva, PagoResumenResponse pago) {
        return switch (reserva.getEstado()) {
            case VENCIDA -> ResultadoCierre.CORRECCION_VENCIDA;
            case CANCELADA -> {
                // Usa el puerto desacoplado si está disponible; si no, consulta DevolucionService.
                boolean tieneDevolucion = devolucionAperturaPort
                        .map(port -> port.existeParaReserva(reserva.getId()))
                        .orElseGet(() -> devolucionService != null
                                && devolucionService.obtenerDetalleAdmin(reserva.getId()) != null);
                if (tieneDevolucion) {
                    yield ResultadoCierre.CON_DEVOLUCION;
                }
                yield pago.estadoPago() == EstadoPago.APROBADO
                        ? ResultadoCierre.SIN_DEVOLUCION
                        : ResultadoCierre.SIN_ABONO;
            }
            default -> null;
        };
    }

    private List<ServicioIncluidoResponse> obtenerServiciosIncluidos(Long paqueteId) {
        if (paqueteId == null) {
            return List.of();
        }
        Map<Long, ServicioIncluidoResponse> serviciosUnicos = new LinkedHashMap<>();
        for (PaqueteServicio ps : paqueteServicioRepository.findByPaqueteIdConDetalle(paqueteId)) {
            var servicio = ps.getProveedorServicio().getServicio();
            serviciosUnicos.putIfAbsent(
                    servicio.getIdServicio(),
                    new ServicioIncluidoResponse(servicio.getIdServicio(), servicio.getNombre())
            );
        }
        return serviciosUnicos.values().stream()
                .sorted(Comparator.comparing(ServicioIncluidoResponse::id))
                .toList();
    }

    private List<ItinerarioDiaResponse> obtenerItinerario(Long paqueteId) {
        if (paqueteId == null) {
            return List.of();
        }
        return itinerarioRepository.findByPaqueteIdOrderByNumeroDiaAsc(paqueteId)
                .stream()
                .map(dia -> new ItinerarioDiaResponse(dia.getNumeroDia(), dia.getDescripcion()))
                .toList();
    }

    private String construirUrlImagenPaquete(Long paqueteId) {
        return paqueteId == null ? null : "/api/paquetes/" + paqueteId + "/imagen";
    }

    private void validarPaginacion(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new SolicitudInvalidaException("La página debe ser >= 0 y el tamaño entre 1 y 100.");
        }
    }
}
