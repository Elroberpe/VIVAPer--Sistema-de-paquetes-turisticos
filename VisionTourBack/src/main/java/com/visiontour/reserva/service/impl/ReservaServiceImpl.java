package com.visiontour.reserva.service.impl;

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
import com.visiontour.reserva.dto.ResultadoCancelacion;
import com.visiontour.reserva.entity.Reserva;
import com.visiontour.reserva.entity.ReservaDecision;
import com.visiontour.reserva.enums.AccionReserva;
import com.visiontour.reserva.enums.EstadoReserva;
import com.visiontour.reserva.enums.ResultadoCierre;
import com.visiontour.reserva.repository.ReservaDecisionRepository;
import com.visiontour.reserva.repository.ReservaRepository;
import com.visiontour.reserva.service.DisponibilidadSalidaService;
import com.visiontour.reserva.service.ReservaService;
import com.visiontour.usuario.entity.Usuario;
import com.visiontour.usuario.repository.UsuarioRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implementación de reglas de negocio, bloqueos ordenados, plazos, retenciones y decisiones de Reserva.
 */
@Service
public class ReservaServiceImpl implements ReservaService {

    private static final BigDecimal MAX_PRECIO_TOTAL = new BigDecimal("9999999999.99");
    // Política Opción B: entre 3 y 6 días antes de la salida se devuelve el 70% del total.
    private static final BigDecimal PORCENTAJE_DEVOLUCION_PARCIAL = new BigDecimal("0.70");
    private static final long DIAS_DEVOLUCION_TOTAL = 7L;
    private static final long DIAS_DEVOLUCION_PARCIAL = 3L;

    private final ReservaRepository reservaRepository;
    private final ReservaDecisionRepository reservaDecisionRepository;
    private final PaqueteRepository paqueteRepository;
    private final SalidaProgramadaRepository salidaProgramadaRepository;
    private final UsuarioRepository usuarioRepository;
    private final DisponibilidadSalidaService disponibilidadSalidaService;
    private final Clock clock;

    public ReservaServiceImpl(
            ReservaRepository reservaRepository,
            ReservaDecisionRepository reservaDecisionRepository,
            PaqueteRepository paqueteRepository,
            SalidaProgramadaRepository salidaProgramadaRepository,
            UsuarioRepository usuarioRepository,
            DisponibilidadSalidaService disponibilidadSalidaService,
            Clock clock) {
        this.reservaRepository = reservaRepository;
        this.reservaDecisionRepository = reservaDecisionRepository;
        this.paqueteRepository = paqueteRepository;
        this.salidaProgramadaRepository = salidaProgramadaRepository;
        this.usuarioRepository = usuarioRepository;
        this.disponibilidadSalidaService = disponibilidadSalidaService;
        this.clock = clock;
    }

    @Override
    public void bloquearSalidaParaCreacion(Long salidaId) {
        if (salidaId == null) {
            throw new RecursoNoEncontradoException("La salida programada no existe.");
        }
        // Primero resolvemos el paquete sin lock para respetar el orden global Paquete -> Salida y evitar deadlocks.
        Long paqueteId = salidaProgramadaRepository.findPaqueteIdBySalidaId(salidaId)
                .orElseThrow(() -> new RecursoNoEncontradoException("La salida programada no existe."));
        PaqueteTuristico paquete = paqueteRepository.findByIdForUpdate(paqueteId)
                .orElseThrow(() -> new RecursoNoEncontradoException("El paquete turístico no existe."));
        SalidaProgramada salida = salidaProgramadaRepository.findByIdForUpdate(salidaId)
                .orElseThrow(() -> new RecursoNoEncontradoException("La salida programada no existe."));

        if (salida.getPaquete() == null || !paquete.getId().equals(salida.getPaquete().getId())) {
            throw new ConflictoNegocioException("SALIDA_NO_ELEGIBLE",
                    "La salida programada no pertenece al paquete indicado.");
        }
    }

    @Override
    public Reserva bloquearParaOperacion(Long reservaId) {
        if (reservaId == null) {
            throw new RecursoNoEncontradoException("La reserva no existe.");
        }
        // Adquirimos lock en orden Salida -> Reserva para serializar cambios de estado con la ocupación de cupos.
        Long salidaId = reservaRepository.findSalidaIdByReservaId(reservaId)
                .orElseThrow(() -> new RecursoNoEncontradoException("La reserva no existe."));
        salidaProgramadaRepository.findByIdForUpdate(salidaId)
                .orElseThrow(() -> new RecursoNoEncontradoException("La salida programada no existe."));
        return reservaRepository.findByIdForUpdate(reservaId)
                .orElseThrow(() -> new RecursoNoEncontradoException("La reserva no existe."));
    }

    @Override
    public Reserva crearPendiente(Long clienteId, Long salidaId, int personas,
                                  BigDecimal precioConsultado, LocalDateTime ahora) {
        Objects.requireNonNull(ahora, "La fecha y hora actual es obligatoria.");
        if (personas <= 0) {
            throw new SolicitudInvalidaException("La cantidad de personas debe ser mayor a cero.");
        }
        if (precioConsultado == null || precioConsultado.compareTo(BigDecimal.ZERO) <= 0) {
            throw new SolicitudInvalidaException("El precio unitario consultado debe ser mayor a cero.");
        }
        if (clienteId == null) {
            throw new RecursoNoEncontradoException("El usuario cliente no existe.");
        }
        if (salidaId == null) {
            throw new RecursoNoEncontradoException("La salida programada no existe.");
        }

        Usuario cliente = usuarioRepository.findById(clienteId)
                .orElseThrow(() -> new RecursoNoEncontradoException("El usuario cliente no existe."));

        // Releemos paquete y salida bajo bloqueo manteniendo el orden Paquete -> Salida.
        Long paqueteId = salidaProgramadaRepository.findPaqueteIdBySalidaId(salidaId)
                .orElseThrow(() -> new RecursoNoEncontradoException("La salida programada no existe."));
        PaqueteTuristico paquete = paqueteRepository.findByIdForUpdate(paqueteId)
                .orElseThrow(() -> new RecursoNoEncontradoException("El paquete turístico no existe."));
        SalidaProgramada salida = salidaProgramadaRepository.findByIdForUpdate(salidaId)
                .orElseThrow(() -> new RecursoNoEncontradoException("La salida programada no existe."));

        if (salida.getPaquete() == null || !paquete.getId().equals(salida.getPaquete().getId())) {
            throw new ConflictoNegocioException("SALIDA_NO_ELEGIBLE",
                    "La salida programada no pertenece al paquete indicado.");
        }

        if (paquete.getEstado() != EstadoPaquete.PUBLICADO || salida.getEstado() != EstadoSalida.DISPONIBLE) {
            throw new ConflictoNegocioException("SALIDA_NO_ELEGIBLE",
                    "La salida o el paquete ya no está disponible para reservar.");
        }

        // Solo se admite reservar hasta dos días calendario antes de la salida, inclusive.
        LocalDate fechaLimiteReserva = salida.getFechaSalida().minusDays(2);
        if (ahora.toLocalDate().isAfter(fechaLimiteReserva)) {
            throw new ConflictoNegocioException("PLAZO_RESERVA_CERRADO",
                    "El plazo para reservar esta salida ha cerrado.");
        }

        BigDecimal precioVigente = paquete.getPrecio();
        if (precioVigente == null || precioConsultado.compareTo(precioVigente) != 0) {
            throw new ConflictoNegocioException("PRECIO_CAMBIADO",
                    "El precio del paquete cambió. Consulta nuevamente antes de reservar.");
        }

        BigDecimal precioTotal = calcularTotalValidado(precioVigente, personas);

        // Validamos capacidad en long para evitar desbordamiento al sumar cantidad solicitada.
        long cuposOcupados = disponibilidadSalidaService.calcularCuposOcupados(salidaId, ahora);
        long cuposTotales = salida.getCuposTotales();
        long cuposDisponibles = cuposTotales - cuposOcupados;
        if (cuposOcupados > cuposTotales || (long) personas > cuposDisponibles) {
            throw new ConflictoNegocioException("CUPOS_INSUFICIENTES",
                    "No hay cupos suficientes disponibles para la cantidad de personas solicitada.");
        }

        Reserva reserva = new Reserva();
        reserva.setCliente(cliente);
        reserva.setSalida(salida);
        reserva.setCantidadPersonas(personas);
        reserva.setPrecioUnitario(precioVigente);
        reserva.setPrecioTotal(precioTotal);
        reserva.setEstado(EstadoReserva.PENDIENTE);
        reserva.setFechaReserva(ahora);
        reserva.setFechaVencimientoCorreccion(null);
        reserva.setReenvioUtilizado(false);
        reserva.setRequiereRevisionManual(false);

        return reservaRepository.save(reserva);
    }

    @Override
    public void confirmarReserva(Reserva r, Long adminId, boolean excepcional,
                                 String motivo, LocalDateTime ahora) {
        Objects.requireNonNull(r, "La reserva es obligatoria.");
        Objects.requireNonNull(ahora, "La fecha y hora actual es obligatoria.");

        if (!estaAbierta(r)) {
            throw new ConflictoNegocioException("La reserva no se encuentra en un estado abierto para confirmar.");
        }

        LocalDateTime limiteSalida = r.getSalida().getFechaSalida().atStartOfDay();
        if (!ahora.isBefore(limiteSalida)) {
            throw new ConflictoNegocioException("No se puede confirmar una reserva cuando ya inició el día de salida.");
        }

        boolean retenidaEfectiva = tieneRetencionEfectiva(r, ahora);
        if (excepcional) {
            if (!retenidaEfectiva) {
                throw new ConflictoNegocioException("Solo se puede confirmar excepcionalmente una reserva retenida.");
            }
            if (motivo == null || motivo.isBlank() || motivo.trim().length() > 500) {
                throw new SolicitudInvalidaException(
                        "El motivo de resolución es obligatorio y no debe superar los 500 caracteres.");
            }
        } else {
            if (r.getEstado() != EstadoReserva.PENDIENTE || retenidaEfectiva) {
                throw new ConflictoNegocioException(
                        "La reserva no puede aprobarse por flujo ordinario; requiere revisión o resolución excepcional.");
            }
        }

        r.setEstado(EstadoReserva.CONFIRMADA);
        r.setFechaVencimientoCorreccion(null);
        r.setRequiereRevisionManual(false);
        reservaRepository.save(r);

        String motivoDecision = (motivo == null || motivo.isBlank()) ? null : motivo.trim();
        registrarDecision(r, adminId, AccionReserva.CONFIRMACION, motivoDecision, ahora);
    }

    @Override
    public void observarReserva(Reserva r, Long adminId, boolean retener,
                                String motivo, LocalDateTime ahora) {
        Objects.requireNonNull(r, "La reserva es obligatoria.");
        Objects.requireNonNull(ahora, "La fecha y hora actual es obligatoria.");

        if (r.getEstado() != EstadoReserva.PENDIENTE) {
            throw new ConflictoNegocioException("Solo se puede observar una reserva en estado PENDIENTE.");
        }
        if (motivo == null || motivo.isBlank() || motivo.trim().length() > 500) {
            throw new SolicitudInvalidaException(
                    "El motivo de observación es obligatorio y no debe superar los 500 caracteres.");
        }

        LocalDateTime limiteSalida = r.getSalida().getFechaSalida().atStartOfDay();

        // Solo la primera observación antes del día de salida abre el plazo original de 24 horas.
        if (!r.isReenvioUtilizado() && ahora.isBefore(limiteSalida)) {
            r.setFechaVencimientoCorreccion(ahora.plusHours(24));
        } else {
            r.setFechaVencimientoCorreccion(null);
        }

        boolean retencionPrevia = r.isRequiereRevisionManual();
        boolean activarRetencion = retencionPrevia
                || retener
                || r.isReenvioUtilizado()
                || !ahora.isBefore(limiteSalida);

        r.setEstado(EstadoReserva.OBSERVADA);
        if (activarRetencion) {
            r.setRequiereRevisionManual(true);
        }
        reservaRepository.save(r);

        // Solo registramos RETENCION en el historial si la marca pasó de false a true.
        if (!retencionPrevia && activarRetencion) {
            String motivoRetencion = resolverMotivoRetencionAlObservar(
                    retener, r.isReenvioUtilizado(), motivo.trim());
            registrarDecision(r, adminId, AccionReserva.RETENCION, motivoRetencion, ahora);
        }
    }

    @Override
    public void validarReenvio(Reserva r, Long clienteId, LocalDateTime ahora) {
        Objects.requireNonNull(r, "La reserva es obligatoria.");
        Objects.requireNonNull(ahora, "La fecha y hora actual es obligatoria.");

        if (clienteId == null || !r.getCliente().getId().equals(clienteId)) {
            throw new AccesoDenegadoNegocioException("No tienes permisos para reenviar el comprobante de esta reserva.");
        }
        if (r.getEstado() != EstadoReserva.OBSERVADA) {
            throw new ConflictoNegocioException("Solo se puede reenviar el comprobante cuando la reserva está observada.");
        }
        if (r.isReenvioUtilizado()) {
            throw new ConflictoNegocioException("Ya se utilizó el único reenvío permitido para esta reserva.");
        }

        LocalDateTime plazo24h = r.getFechaVencimientoCorreccion();
        if (plazo24h == null) {
            throw new ConflictoNegocioException("La reserva no cuenta con un plazo vigente para reenviar el comprobante.");
        }

        LocalDateTime limiteSalida = r.getSalida().getFechaSalida().atStartOfDay();
        boolean ordinario = plazo24h.isBefore(limiteSalida);
        LocalDateTime limiteEfectivo = ordinario ? plazo24h : limiteSalida;

        if (!ahora.isBefore(limiteEfectivo)) {
            throw new ConflictoNegocioException("PLAZO_RESERVA_CERRADO",
                    "El plazo para reenviar el comprobante ha vencido.");
        }
    }

    @Override
    public void registrarReenvio(Reserva r) {
        Objects.requireNonNull(r, "La reserva es obligatoria.");
        // Se conserva requiereRevisionManual previo, se consume el reenvío único y se limpia el plazo activo.
        r.setReenvioUtilizado(true);
        r.setFechaVencimientoCorreccion(null);
        r.setEstado(EstadoReserva.PENDIENTE);
        reservaRepository.save(r);
    }

    @Override
    public void retenerReserva(Reserva r, Long actorId, String motivo, LocalDateTime ahora) {
        Objects.requireNonNull(r, "La reserva es obligatoria.");
        Objects.requireNonNull(ahora, "La fecha y hora actual es obligatoria.");

        if (motivo == null || motivo.isBlank() || motivo.trim().length() > 500) {
            throw new SolicitudInvalidaException(
                    "El motivo de retención es obligatorio y no debe superar los 500 caracteres.");
        }
        if (!estaAbierta(r)) {
            throw new ConflictoNegocioException("Solo se puede retener una reserva abierta.");
        }
        if (!ocupaCupos(r, ahora)) {
            throw new ConflictoNegocioException("La reserva ya liberó cupos por vencimiento y no puede retenerse.");
        }
        if (tieneRetencionEfectiva(r, ahora)) {
            throw new ConflictoNegocioException("La reserva ya cuenta con retención efectiva.");
        }

        r.setRequiereRevisionManual(true);
        reservaRepository.save(r);
        registrarDecision(r, actorId, AccionReserva.RETENCION, motivo.trim(), ahora);
    }

    @Override
    public void cancelarSinAbono(Reserva r, Long adminId, String motivo, LocalDateTime ahora) {
        Objects.requireNonNull(r, "La reserva es obligatoria.");
        Objects.requireNonNull(ahora, "La fecha y hora actual es obligatoria.");

        if (motivo == null || motivo.isBlank() || motivo.trim().length() > 500) {
            throw new SolicitudInvalidaException(
                    "El motivo de cancelación es obligatorio y no debe superar los 500 caracteres.");
        }
        if (!estaAbierta(r)) {
            throw new ConflictoNegocioException("La reserva no se encuentra abierta para cancelar.");
        }
        if (!tieneRetencionEfectiva(r, ahora)) {
            throw new ConflictoNegocioException(
                    "Solo se puede cancelar sin abono una reserva con retención efectiva.");
        }

        r.setEstado(EstadoReserva.CANCELADA);
        r.setFechaVencimientoCorreccion(null);
        r.setRequiereRevisionManual(false);
        reservaRepository.save(r);
        registrarDecision(r, adminId, AccionReserva.CANCELACION, motivo.trim(), ahora);
    }

    @Override
    public ResultadoCancelacion cancelarReserva(Reserva r, Long adminId, String motivo,
                                                BigDecimal montoDevolucion, LocalDateTime ahora) {
        Objects.requireNonNull(r, "La reserva es obligatoria.");
        Objects.requireNonNull(ahora, "La fecha y hora actual es obligatoria.");

        if (motivo == null || motivo.isBlank() || motivo.trim().length() > 500) {
            throw new SolicitudInvalidaException(
                    "El motivo de cancelación es obligatorio y no debe superar los 500 caracteres.");
        }

        ResultadoCancelacion resultado;
        if (r.getEstado() == EstadoReserva.CONFIRMADA) {
            if (montoDevolucion != null) {
                throw new SolicitudInvalidaException(
                        "No se debe enviar montoDevolucion al cancelar una reserva confirmada.");
            }
            long diasAnticipacion = ChronoUnit.DAYS.between(
                    ahora.toLocalDate(), r.getSalida().getFechaSalida());
            // Una reserva confirmada no puede cancelarse el mismo día del viaje ni después.
            if (diasAnticipacion <= 0) {
                throw new ConflictoNegocioException(
                        "SALIDA_YA_INICIADA",
                        "No se puede cancelar una reserva confirmada cuya fecha de salida ya llegó o pasó.");
            }

            if (diasAnticipacion >= DIAS_DEVOLUCION_TOTAL) {
                resultado = new ResultadoCancelacion(
                        ResultadoCierre.CON_DEVOLUCION, true, 100, r.getPrecioTotal(), false);
            } else if (diasAnticipacion >= DIAS_DEVOLUCION_PARCIAL) {
                BigDecimal montoParcial = r.getPrecioTotal()
                        .multiply(PORCENTAJE_DEVOLUCION_PARCIAL)
                        .setScale(2, RoundingMode.HALF_UP);
                resultado = new ResultadoCancelacion(
                        ResultadoCierre.CON_DEVOLUCION, true, 70, montoParcial, false);
            } else {
                // Entre 1 y 2 días antes: se cancela la reserva pero sin devolución de dinero.
                resultado = new ResultadoCancelacion(
                        ResultadoCierre.SIN_DEVOLUCION, false, 0, null, false);
            }
        } else if (estaAbierta(r)) {
            if (!tieneRetencionEfectiva(r, ahora)) {
                throw new ConflictoNegocioException(
                        "CANCELACION_NO_ELEGIBLE",
                        "Solo se puede cancelar una reserva confirmada o con retención efectiva.");
            }
            BigDecimal montoValidado = validarMontoDevolucionRetenida(montoDevolucion);
            resultado = new ResultadoCancelacion(
                    ResultadoCierre.CON_DEVOLUCION, true, 100, montoValidado, true);
        } else {
            throw new ConflictoNegocioException(
                    "CANCELACION_NO_ELEGIBLE",
                    "La reserva no se encuentra en un estado elegible para cancelar.");
        }

        // Liberamos cupos cambiando a CANCELADA y limpiando cualquier retención o plazo pendiente.
        r.setEstado(EstadoReserva.CANCELADA);
        r.setFechaVencimientoCorreccion(null);
        r.setRequiereRevisionManual(false);
        reservaRepository.save(r);
        registrarDecision(r, adminId, AccionReserva.CANCELACION, motivo.trim(), ahora);

        return resultado;
    }

    private BigDecimal validarMontoDevolucionRetenida(BigDecimal montoDevolucion) {
        if (montoDevolucion == null || montoDevolucion.compareTo(BigDecimal.ZERO) <= 0) {
            throw new SolicitudInvalidaException(
                    "El monto a devolver es obligatorio y debe ser mayor a 0 para cancelar una reserva retenida con abono.");
        }
        if (montoDevolucion.stripTrailingZeros().scale() > 2) {
            throw new SolicitudInvalidaException("El monto a devolver no debe tener más de 2 decimales.");
        }
        if (montoDevolucion.compareTo(MAX_PRECIO_TOTAL) > 0) {
            throw new SolicitudInvalidaException("El monto a devolver excede el máximo permitido.");
        }
        return montoDevolucion.setScale(2, RoundingMode.UNNECESSARY);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void procesarLimites(Long reservaId) {
        if (reservaId == null) {
            return;
        }
        // Releemos bajo bloqueo ordenado Salida -> Reserva y capturamos la hora después de adquirir los locks.
        Optional<Long> salidaIdOpt = reservaRepository.findSalidaIdByReservaId(reservaId);
        if (salidaIdOpt.isEmpty()) {
            return;
        }
        salidaProgramadaRepository.findByIdForUpdate(salidaIdOpt.get());
        Optional<Reserva> reservaOpt = reservaRepository.findByIdForUpdate(reservaId);
        if (reservaOpt.isEmpty()) {
            return;
        }

        Reserva reserva = reservaOpt.get();
        LocalDateTime ahora = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);

        if (!estaAbierta(reserva)) {
            return;
        }

        LocalDateTime limiteSalida = reserva.getSalida().getFechaSalida().atStartOfDay();
        LocalDateTime plazo = reserva.getFechaVencimientoCorreccion();

        // 1. Vencimiento ordinario: 24 h vencidas antes de la salida sin retención.
        if (reserva.getEstado() == EstadoReserva.OBSERVADA
                && !reserva.isRequiereRevisionManual()
                && plazo != null
                && plazo.isBefore(limiteSalida)
                && !ahora.isBefore(plazo)) {
            reserva.setEstado(EstadoReserva.VENCIDA);
            reserva.setFechaVencimientoCorreccion(null);
            reservaRepository.save(reserva);
            registrarDecision(reserva, null, AccionReserva.VENCIMIENTO,
                    "Plazo de corrección ordinaria vencido", ahora);
            return;
        }

        // 2. Llegada de fecha de salida sin vencimiento ordinario previo: retener si es nueva y limpiar plazo.
        if (!ahora.isBefore(limiteSalida)) {
            boolean retencionPrevia = reserva.isRequiereRevisionManual();
            boolean requiereGuardar = false;

            if (!retencionPrevia) {
                reserva.setRequiereRevisionManual(true);
                requiereGuardar = true;
            }
            if (reserva.getFechaVencimientoCorreccion() != null) {
                reserva.setFechaVencimientoCorreccion(null);
                requiereGuardar = true;
            }
            if (requiereGuardar) {
                reservaRepository.save(reserva);
            }
            if (!retencionPrevia) {
                String motivoSistema = reserva.getEstado() == EstadoReserva.PENDIENTE
                        ? "Reserva pendiente al alcanzar la fecha de salida"
                        : "Corrección interrumpida por llegada de la fecha de salida";
                registrarDecision(reserva, null, AccionReserva.RETENCION, motivoSistema, ahora);
            }
        }
    }

    @Override
    public void verificarAcceso(Long reservaId, Long actorId, boolean esAdmin) {
        if (reservaId == null) {
            throw new RecursoNoEncontradoException("La reserva no existe.");
        }
        Reserva reserva = reservaRepository.findById(reservaId)
                .orElseThrow(() -> new RecursoNoEncontradoException("La reserva no existe."));
        if (esAdmin) {
            return;
        }
        if (actorId == null || !reserva.getCliente().getId().equals(actorId)) {
            throw new AccesoDenegadoNegocioException("No tienes permisos para acceder a esta reserva.");
        }
    }

    private BigDecimal calcularTotalValidado(BigDecimal precioUnitario, int personas) {
        BigDecimal total = precioUnitario.multiply(BigDecimal.valueOf(personas));
        if (total.scale() > 2) {
            total = total.setScale(2, RoundingMode.UNNECESSARY);
        }
        if (total.compareTo(BigDecimal.ZERO) <= 0 || total.compareTo(MAX_PRECIO_TOTAL) > 0) {
            throw new SolicitudInvalidaException("El importe total de la reserva excede el máximo permitido.");
        }
        return total;
    }

    private boolean estaAbierta(Reserva reserva) {
        return reserva.getEstado() == EstadoReserva.PENDIENTE
                || reserva.getEstado() == EstadoReserva.OBSERVADA;
    }

    private boolean esVencidaOrdinariaSinMaterializar(Reserva reserva, LocalDateTime ahora) {
        LocalDateTime limiteSalida = reserva.getSalida().getFechaSalida().atStartOfDay();
        LocalDateTime plazo = reserva.getFechaVencimientoCorreccion();
        return reserva.getEstado() == EstadoReserva.OBSERVADA
                && !reserva.isRequiereRevisionManual()
                && plazo != null
                && plazo.isBefore(limiteSalida)
                && !ahora.isBefore(plazo);
    }

    private boolean ocupaCupos(Reserva reserva, LocalDateTime ahora) {
        if (reserva.getEstado() == EstadoReserva.PENDIENTE || reserva.getEstado() == EstadoReserva.CONFIRMADA) {
            return true;
        }
        if (reserva.getEstado() != EstadoReserva.OBSERVADA) {
            return false;
        }
        if (reserva.isRequiereRevisionManual() || reserva.getFechaVencimientoCorreccion() == null) {
            return true;
        }
        LocalDateTime limiteSalida = reserva.getSalida().getFechaSalida().atStartOfDay();
        LocalDateTime plazo = reserva.getFechaVencimientoCorreccion();
        return !plazo.isBefore(limiteSalida) || ahora.isBefore(plazo);
    }

    private boolean tieneRetencionEfectiva(Reserva reserva, LocalDateTime ahora) {
        if (!estaAbierta(reserva)) {
            return false;
        }
        if (reserva.isRequiereRevisionManual()) {
            return true;
        }
        if (esVencidaOrdinariaSinMaterializar(reserva, ahora)) {
            return false;
        }
        LocalDateTime limiteSalida = reserva.getSalida().getFechaSalida().atStartOfDay();
        return !ahora.isBefore(limiteSalida);
    }

    private String resolverMotivoRetencionAlObservar(boolean retenerSolicitado,
                                                     boolean reenvioUtilizado,
                                                     String motivoObservacion) {
        if (retenerSolicitado) {
            return motivoObservacion;
        }
        if (reenvioUtilizado) {
            return "Segundo comprobante rechazado";
        }
        return "Observación realizada al alcanzar la fecha de salida";
    }

    private void registrarDecision(Reserva reserva, Long actorId, AccionReserva accion,
                                   String motivo, LocalDateTime fecha) {
        ReservaDecision decision = new ReservaDecision();
        decision.setReserva(reserva);
        decision.setActorId(actorId);
        decision.setAccion(accion);
        decision.setMotivo(motivo);
        decision.setFecha(fecha);
        reservaDecisionRepository.save(decision);
    }
    @Override
    public void registrarDecisionDevolucion(
            Reserva reserva,
            Long adminId,
            String observacion,
            LocalDateTime ahora
    ) {
        if (reserva == null || adminId == null || ahora == null) {
            throw new SolicitudInvalidaException(
                    "Los datos de la decisión de devolución son obligatorios."
            );
        }

        if (observacion != null && observacion.length() > 500) {
            throw new SolicitudInvalidaException(
                    "La observación no debe superar los 500 caracteres."
            );
        }

        String motivo = observacion == null || observacion.isBlank()
                ? null
                : observacion.trim();

        registrarDecision(
                reserva,
                adminId,
                AccionReserva.DEVOLUCION,
                motivo,
                ahora
        );
    }
}
