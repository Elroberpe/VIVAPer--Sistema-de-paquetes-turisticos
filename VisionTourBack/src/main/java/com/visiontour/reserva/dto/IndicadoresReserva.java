package com.visiontour.reserva.dto;

import java.time.LocalDateTime;

/**
 * Indicadores calculados en memoria sobre plazo efectivo, retención y elegibilidad de reenvío.
 */
public record IndicadoresReserva(
        LocalDateTime fechaVencimientoCorreccion,
        boolean reenvioUtilizado,
        boolean requiereRevisionManual,
        boolean permiteReenvio
) {
}
