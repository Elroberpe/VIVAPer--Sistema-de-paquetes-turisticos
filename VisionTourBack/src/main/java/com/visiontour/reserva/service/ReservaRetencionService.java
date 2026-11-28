package com.visiontour.reserva.service;

import com.visiontour.common.exception.AccesoDenegadoNegocioException;
import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.reserva.dto.ReservaDetalleResponse;
import com.visiontour.reserva.dto.RetenerReservaRequest;
import com.visiontour.reserva.entity.Reserva;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Caso de uso administrativo para retener una reserva abierta y devolver su detalle actualizado.
 */
@Service
public class ReservaRetencionService {

    private final ReservaService reservaService;
    private final ReservaConsultaService reservaConsultaService;
    private final Clock clock;

    public ReservaRetencionService(
            ReservaService reservaService,
            ReservaConsultaService reservaConsultaService,
            Clock clock) {
        this.reservaService = reservaService;
        this.reservaConsultaService = reservaConsultaService;
        this.clock = clock;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ReservaDetalleResponse retener(Long reservaId, Long adminId, RetenerReservaRequest datos) {
        if (adminId == null) {
            throw new AccesoDenegadoNegocioException("Se requiere un administrador autenticado para retener la reserva.");
        }
        if (datos == null || datos.motivo() == null || datos.motivo().isBlank() || datos.motivo().trim().length() > 500) {
            throw new SolicitudInvalidaException(
                    "El motivo de retención es obligatorio y no debe superar los 500 caracteres.");
        }

        // Adquirimos bloqueo Salida -> Reserva y capturamos la hora después de bloquear.
        Reserva reserva = reservaService.bloquearParaOperacion(reservaId);
        LocalDateTime ahora = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
        reservaService.retenerReserva(reserva, adminId, datos.motivo().trim(), ahora);

        // Construimos el detalle dentro de la misma transacción ya abierta.
        return reservaConsultaService.construirDetalle(reserva, adminId, true, ahora);
    }
}
