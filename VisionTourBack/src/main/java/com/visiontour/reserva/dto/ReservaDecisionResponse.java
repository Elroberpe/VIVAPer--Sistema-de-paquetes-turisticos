package com.visiontour.reserva.dto;

import com.visiontour.reserva.enums.AccionReserva;
import java.time.LocalDateTime;

public record ReservaDecisionResponse(
        AccionReserva accion,
        Long actorId,
        String motivo,
        LocalDateTime fecha
) {}
