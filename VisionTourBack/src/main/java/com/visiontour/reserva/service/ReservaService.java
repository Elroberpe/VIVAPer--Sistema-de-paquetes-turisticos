package com.visiontour.reserva.service;

import com.visiontour.reserva.dto.ResultadoCancelacion;
import com.visiontour.reserva.entity.Reserva;
import java.math.BigDecimal;
import java.time.LocalDateTime;


/**
 * Contrato Java del módulo de Reservas consumido por el coordinador, consultas y scheduler.
 */
public interface ReservaService {

    // Creación y bloqueo
    void bloquearSalidaParaCreacion(Long salidaId);

    Reserva bloquearParaOperacion(Long reservaId);

    Reserva crearPendiente(Long clienteId, Long salidaId, int personas,
                           BigDecimal precioConsultado, LocalDateTime ahora);

    // Cambios de estado
    void confirmarReserva(Reserva r, Long adminId, boolean excepcional,
                          String motivo, LocalDateTime ahora);

    void observarReserva(Reserva r, Long adminId, boolean retener,
                         String motivo, LocalDateTime ahora);

    void validarReenvio(Reserva r, Long clienteId, LocalDateTime ahora);

    void registrarReenvio(Reserva r);

    void retenerReserva(Reserva r, Long actorId, String motivo, LocalDateTime ahora);

    void cancelarSinAbono(Reserva r, Long adminId, String motivo, LocalDateTime ahora);

    ResultadoCancelacion cancelarReserva(Reserva r, Long adminId, String motivo,
                                         BigDecimal montoDevolucion, LocalDateTime ahora);

    // Scheduler y consultas
    void procesarLimites(Long reservaId);

    void verificarAcceso(Long reservaId, Long actorId, boolean esAdmin);

    void registrarDecisionDevolucion(
            Reserva reserva,
            Long adminId,
            String observacion,
            LocalDateTime ahora
    );
}
