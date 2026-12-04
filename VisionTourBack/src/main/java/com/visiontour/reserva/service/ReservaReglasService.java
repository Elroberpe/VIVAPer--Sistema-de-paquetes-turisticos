package com.visiontour.reserva.service;

import com.visiontour.reserva.dto.DisponibilidadSalidaResponse;
import com.visiontour.reserva.dto.IndicadoresReserva;
import com.visiontour.reserva.entity.Reserva;
import com.visiontour.reserva.entity.ReservaDecision;
import com.visiontour.reserva.enums.AccionReserva;
import com.visiontour.reserva.enums.EstadoReserva;
import com.visiontour.reserva.enums.ResultadoCierre;
import com.visiontour.reserva.exception.ReglaReservaException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;

/**
 * Reglas puras de DV1. No es un bean ni reemplaza ReservaServiceImpl.
 * El futuro servicio transaccional debe autorizar, bloquear y cargar datos reales,
 * aplicar estas reglas y persistir reserva + decisiones en la misma transacción.
 * PagoService verifica estado/versiones financieras y abono antes del cierre.
 */
@Slf4j
public final class ReservaReglasService {
    private static final BigDecimal MAX_UNITARIO = new BigDecimal("99999999.99");
    private static final BigDecimal MAX_TOTAL = new BigDecimal("9999999999.99");

    /** Datos internos obtenidos bajo bloqueo; no es entidad ni DTO HTTP de Paquetes. */
    public record DatosSalida(
            Long id,
            LocalDate fechaSalida,
            int cuposTotales,
            BigDecimal precio,
            boolean paquetePublicado,
            boolean salidaDisponible
    ) {}

    public Reserva crearPendiente(Long clienteId, DatosSalida salida, int personas,
            BigDecimal precioConsultado, long ocupados, LocalDateTime ahora) {
        validarId(clienteId);
        validarSalida(salida);
        ahora = segundos(ahora);
        if (personas <= 0 || precioConsultado == null || precioConsultado.signum() <= 0
                || precioConsultado.scale() > 2 || precioConsultado.compareTo(MAX_UNITARIO) > 0) {
            throw invalida("La cantidad y el precio consultado deben ser válidos.");
        }
        validarOcupacion(ocupados);
        if (!salida.paquetePublicado() || !salida.salidaDisponible()) {
            throw conflicto("SALIDA_NO_ELEGIBLE", "El paquete o la salida no están disponibles.");
        }
        if (ahora.toLocalDate().isAfter(salida.fechaSalida().minusDays(2))) {
            throw conflicto("PLAZO_RESERVA_CERRADO", "El plazo para nuevas reservas terminó.");
        }
        if (salida.precio().compareTo(precioConsultado) != 0) {
            throw conflicto("PRECIO_CAMBIADO", "El precio vigente cambió; consulta nuevamente el paquete.");
        }
        if (personas > (long) salida.cuposTotales() - ocupados) {
            throw conflicto("CUPOS_INSUFICIENTES", "No hay cupos suficientes para esta reserva.");
        }
        BigDecimal total = salida.precio().multiply(BigDecimal.valueOf(personas)).setScale(2);
        if (total.compareTo(MAX_TOTAL) > 0) {
            throw invalida("El importe total supera el límite permitido.");
        }
        var reserva = new Reserva();
        reserva.setClienteId(clienteId);
        reserva.setSalidaId(salida.id());
        reserva.setCantidadPersonas(personas);
        reserva.setPrecioUnitario(salida.precio().setScale(2));
        reserva.setPrecioTotal(total);
        reserva.setEstado(EstadoReserva.PENDIENTE);
        reserva.setFechaReserva(ahora);
        return reserva;
    }

    public DisponibilidadSalidaResponse consultarDisponibilidad(
            DatosSalida salida, long ocupados, LocalDateTime ahora) {
        validarSalida(salida);
        validarOcupacion(ocupados);
        ahora = segundos(ahora);
        if (ocupados > salida.cuposTotales()) {
            log.warn("Ocupación superior a la capacidad de la salida {}", salida.id());
            return new DisponibilidadSalidaResponse(salida.cuposTotales(), 0, false);
        }
        int disponibles = (int) (salida.cuposTotales() - ocupados);
        boolean permite = salida.paquetePublicado() && salida.salidaDisponible()
                && !ahora.toLocalDate().isAfter(salida.fechaSalida().minusDays(2)) && disponibles > 0;
        return new DisponibilidadSalidaResponse(salida.cuposTotales(), disponibles, permite);
    }

    public boolean ocupaCupos(Reserva reserva, LocalDate salida, LocalDateTime ahora) {
        validarReserva(reserva);
        return switch (reserva.getEstado()) {
            case PENDIENTE, CONFIRMADA -> true;
            case OBSERVADA -> !vencimientoOrdinario(reserva, salida, segundos(ahora));
            case VENCIDA, CANCELADA -> false;
        };
    }

    public boolean retencionEfectiva(Reserva reserva, LocalDate salida, LocalDateTime ahora) {
        validarReserva(reserva);
        ahora = segundos(ahora);
        return abierta(reserva) && !vencimientoOrdinario(reserva, salida, ahora)
                && (reserva.isRequiereRevisionManual() || !ahora.isBefore(inicioSalida(salida)));
    }

    public IndicadoresReserva calcularIndicadores(Reserva reserva, LocalDate salida,
            boolean pagoRechazado, int numeroVersion, Long actorId, boolean esAdmin, LocalDateTime ahora) {
        validarReserva(reserva);
        ahora = segundos(ahora);
        LocalDateTime limite = limiteActivo(reserva, salida, ahora);
        boolean permite = !esAdmin && actorId != null && actorId.equals(reserva.getClienteId())
                && reserva.getEstado() == EstadoReserva.OBSERVADA && pagoRechazado
                && numeroVersion == 1 && !reserva.isReenvioUtilizado() && limite != null;
        return new IndicadoresReserva(limite, reserva.isReenvioUtilizado(),
                retencionEfectiva(reserva, salida, ahora), permite);
    }

    public ResultadoCierre resultadoCierre(Reserva reserva) {
        validarReserva(reserva);
        return switch (reserva.getEstado()) {
            case CANCELADA -> ResultadoCierre.SIN_ABONO;
            case VENCIDA -> ResultadoCierre.CORRECCION_VENCIDA;
            default -> null;
        };
    }

    public List<ReservaDecision> observar(Reserva reserva, LocalDate salida, Long adminId,
            boolean retener, String motivo, LocalDateTime ahora) {
        validarPersistida(reserva);
        validarId(adminId);
        motivo = motivoObligatorio(motivo);
        ahora = segundos(ahora);
        exigir(reserva.getEstado() == EstadoReserva.PENDIENTE, "Solo se puede observar una reserva pendiente.");
        boolean llegoSalida = !ahora.isBefore(inicioSalida(salida));
        boolean segundoRechazo = reserva.isReenvioUtilizado();
        String causa = retener ? motivo : segundoRechazo
                ? "Segundo comprobante rechazado" : "Inicio del día de salida alcanzado";
        var decisiones = new ArrayList<ReservaDecision>();
        if (retener || segundoRechazo || llegoSalida) {
            activarRetencion(reserva, adminId, causa, ahora, decisiones);
        }
        reserva.setEstado(EstadoReserva.OBSERVADA);
        reserva.setFechaVencimientoCorreccion(segundoRechazo || llegoSalida ? null : ahora.plusHours(24));
        return List.copyOf(decisiones);
    }

    /** Solo reglas de Reserva: el Workflow valida también Pago RECHAZADO y versión 1. */
    public void validarReenvio(Reserva reserva, LocalDate salida, Long clienteId, LocalDateTime ahora) {
        validarPersistida(reserva);
        if (clienteId == null || !clienteId.equals(reserva.getClienteId())) {
            throw new ReglaReservaException(HttpStatus.FORBIDDEN, "ACCESO_DENEGADO", "La reserva pertenece a otro cliente.");
        }
        exigir(reserva.getEstado() == EstadoReserva.OBSERVADA && !reserva.isReenvioUtilizado()
                && limiteActivo(reserva, salida, segundos(ahora)) != null, "La reserva no admite otro reenvío.");
    }

    public void reenviar(Reserva reserva, LocalDate salida, Long clienteId, LocalDateTime ahora) {
        validarReenvio(reserva, salida, clienteId, ahora);
        reserva.setEstado(EstadoReserva.PENDIENTE);
        reserva.setReenvioUtilizado(true);
        reserva.setFechaVencimientoCorreccion(null);
    }

    public List<ReservaDecision> retener(Reserva reserva, LocalDate salida, Long adminId,
            String motivo, LocalDateTime ahora) {
        validarPersistida(reserva);
        validarId(adminId);
        motivo = motivoObligatorio(motivo);
        ahora = segundos(ahora);
        exigir(abierta(reserva) && ocupaCupos(reserva, salida, ahora)
                && !retencionEfectiva(reserva, salida, ahora), "La reserva no admite una nueva retención.");
        var decisiones = new ArrayList<ReservaDecision>();
        activarRetencion(reserva, adminId, motivo, ahora, decisiones);
        return List.copyOf(decisiones);
    }

    /** El Workflow debe comprobar previamente el abono íntegro, único y la versión del pago. */
    public List<ReservaDecision> confirmar(Reserva reserva, LocalDate salida, Long adminId,
            boolean excepcional, String motivo, LocalDateTime ahora) {
        validarPersistida(reserva);
        validarId(adminId);
        ahora = segundos(ahora);
        motivo = excepcional ? motivoObligatorio(motivo) : motivoOpcional(motivo);
        exigir(ahora.isBefore(inicioSalida(salida)), "No se puede confirmar desde el día de salida.");
        boolean retenida = retencionEfectiva(reserva, salida, ahora);
        exigir(excepcional ? abierta(reserva) && retenida
                : reserva.getEstado() == EstadoReserva.PENDIENTE && !retenida,
                "La reserva no admite esta forma de confirmación.");
        var decisiones = new ArrayList<ReservaDecision>();
        if (excepcional) activarRetencion(reserva, adminId, motivo, ahora, decisiones);
        cerrar(reserva, EstadoReserva.CONFIRMADA);
        decisiones.add(decision(reserva, adminId, AccionReserva.CONFIRMACION, motivo, ahora));
        return List.copyOf(decisiones);
    }

    /** Solo después de que DV2/ADMIN verifique la ausencia de cualquier abono. */
    public List<ReservaDecision> cancelarSinAbono(Reserva reserva, LocalDate salida,
            Long adminId, String motivo, LocalDateTime ahora) {
        validarPersistida(reserva);
        validarId(adminId);
        motivo = motivoObligatorio(motivo);
        ahora = segundos(ahora);
        exigir(retencionEfectiva(reserva, salida, ahora), "Solo puede resolverse una reserva abierta retenida.");
        var decisiones = new ArrayList<ReservaDecision>();
        activarRetencion(reserva, adminId, motivo, ahora, decisiones);
        cerrar(reserva, EstadoReserva.CANCELADA);
        decisiones.add(decision(reserva, adminId, AccionReserva.CANCELACION, motivo, ahora));
        return List.copyOf(decisiones);
    }

    public List<ReservaDecision> procesarLimites(Reserva reserva, LocalDate salida, LocalDateTime ahora) {
        validarPersistida(reserva);
        ahora = segundos(ahora);
        if (!abierta(reserva)) return List.of();
        if (reserva.getEstado() == EstadoReserva.OBSERVADA
                && reserva.getFechaVencimientoCorreccion() == null && !reserva.isRequiereRevisionManual()) {
            log.warn("Reserva observada {} sin plazo ni retención; requiere revisión", reserva.getId());
        }
        if (vencimientoOrdinario(reserva, salida, ahora)) {
            cerrar(reserva, EstadoReserva.VENCIDA);
            return List.of(decision(reserva, null, AccionReserva.VENCIMIENTO,
                    "Plazo ordinario de corrección agotado", ahora));
        }
        var decisiones = new ArrayList<ReservaDecision>();
        if (!ahora.isBefore(inicioSalida(salida))) {
            activarRetencion(reserva, null, "Inicio del día de salida alcanzado", ahora, decisiones);
            reserva.setFechaVencimientoCorreccion(null);
        }
        return List.copyOf(decisiones);
    }

    private boolean vencimientoOrdinario(Reserva reserva, LocalDate salida, LocalDateTime ahora) {
        LocalDateTime plazo = reserva.getFechaVencimientoCorreccion();
        return reserva.getEstado() == EstadoReserva.OBSERVADA && !reserva.isRequiereRevisionManual()
                && plazo != null && plazo.isBefore(inicioSalida(salida)) && !ahora.isBefore(plazo);
    }

    private LocalDateTime limiteActivo(Reserva reserva, LocalDate salida, LocalDateTime ahora) {
        LocalDateTime plazo = reserva.getFechaVencimientoCorreccion();
        if (reserva.getEstado() != EstadoReserva.OBSERVADA || plazo == null) return null;
        LocalDateTime limite = plazo.isBefore(inicioSalida(salida)) ? plazo : inicioSalida(salida);
        return ahora.isBefore(limite) ? limite : null;
    }

    private void activarRetencion(Reserva reserva, Long actor, String motivo,
            LocalDateTime ahora, List<ReservaDecision> decisiones) {
        if (!reserva.isRequiereRevisionManual()) {
            reserva.setRequiereRevisionManual(true);
            decisiones.add(decision(reserva, actor, AccionReserva.RETENCION, motivo, ahora));
        }
    }

    private ReservaDecision decision(Reserva reserva, Long actor, AccionReserva accion,
            String motivo, LocalDateTime ahora) {
        var decision = new ReservaDecision();
        decision.setReservaId(reserva.getId());
        decision.setActorId(actor);
        decision.setAccion(accion);
        decision.setMotivo(motivo);
        decision.setFecha(ahora);
        return decision;
    }

    private void cerrar(Reserva reserva, EstadoReserva estado) {
        reserva.setEstado(estado);
        reserva.setFechaVencimientoCorreccion(null);
        reserva.setRequiereRevisionManual(false);
    }

    private boolean abierta(Reserva reserva) {
        return reserva.getEstado() == EstadoReserva.PENDIENTE || reserva.getEstado() == EstadoReserva.OBSERVADA;
    }

    private void validarReserva(Reserva reserva) {
        Objects.requireNonNull(reserva, "La reserva es obligatoria.");
        Objects.requireNonNull(reserva.getEstado(), "La reserva debe tener un estado.");
    }

    private void validarPersistida(Reserva reserva) {
        validarReserva(reserva);
        validarId(reserva.getId());
    }

    private void validarId(Long id) {
        if (id == null || id <= 0) throw invalida("El identificador debe ser positivo.");
    }

    private void validarSalida(DatosSalida salida) {
        Objects.requireNonNull(salida, "La salida es obligatoria.");
        validarId(salida.id());
        Objects.requireNonNull(salida.fechaSalida(), "La fecha de salida es obligatoria.");
        if (salida.cuposTotales() <= 0 || salida.precio() == null || salida.precio().signum() <= 0
                || salida.precio().scale() > 2 || salida.precio().compareTo(MAX_UNITARIO) > 0) {
            throw new IllegalStateException("Datos de salida inconsistentes.");
        }
    }

    private void validarOcupacion(long ocupados) {
        if (ocupados < 0) throw new IllegalStateException("La ocupación no puede ser negativa.");
    }

    private LocalDateTime inicioSalida(LocalDate salida) {
        return Objects.requireNonNull(salida, "La fecha de salida es obligatoria.").atStartOfDay();
    }

    private LocalDateTime segundos(LocalDateTime ahora) {
        return Objects.requireNonNull(ahora, "La hora es obligatoria.").truncatedTo(ChronoUnit.SECONDS);
    }

    private String motivoObligatorio(String motivo) {
        String normalizado = motivoOpcional(motivo);
        if (normalizado == null) throw invalida("El motivo es obligatorio.");
        return normalizado;
    }

    private String motivoOpcional(String motivo) {
        if (motivo == null || motivo.isBlank()) return null;
        String normalizado = motivo.strip();
        if (normalizado.length() > 500) throw invalida("El motivo no puede superar 500 caracteres.");
        return normalizado;
    }

    private void exigir(boolean condicion, String mensaje) {
        if (!condicion) throw conflicto("ESTADO_RESERVA_INCOMPATIBLE", mensaje);
    }

    private ReglaReservaException conflicto(String codigo, String mensaje) {
        return new ReglaReservaException(HttpStatus.CONFLICT, codigo, mensaje);
    }

    private ReglaReservaException invalida(String mensaje) {
        return new ReglaReservaException(HttpStatus.BAD_REQUEST, "DATOS_RESERVA_INVALIDOS", mensaje);
    }
}
