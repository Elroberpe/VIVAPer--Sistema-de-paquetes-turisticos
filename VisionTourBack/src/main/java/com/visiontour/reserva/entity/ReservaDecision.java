package com.visiontour.reserva.entity;

import com.visiontour.reserva.enums.AccionReserva;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Modelo de seis campos; pendiente el mapeo JPA y la persistencia transaccional. */
@Getter
@Setter
@NoArgsConstructor
public class ReservaDecision {
    private Long id;
    private Long reservaId;
    private Long actorId;
    private AccionReserva accion;
    private String motivo;
    private LocalDateTime fecha;
}
