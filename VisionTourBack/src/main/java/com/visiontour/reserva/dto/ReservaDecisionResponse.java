package com.visiontour.reserva.dto;

import com.visiontour.reserva.enums.AccionReserva;
import java.time.LocalDateTime;

/**
 * Elemento del historial mínimo de decisiones administrativas expuesto solo a ADMIN.
 */
public record ReservaDecisionResponse(
        AccionReserva accion,
        Long actorId,
        String motivo,
        LocalDateTime fecha
) {
}
