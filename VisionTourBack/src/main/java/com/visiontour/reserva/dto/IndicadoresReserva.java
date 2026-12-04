package com.visiontour.reserva.dto;

import java.time.LocalDateTime;

public record IndicadoresReserva(
        LocalDateTime fechaVencimientoCorreccion,
        boolean reenvioUtilizado,
        boolean requiereRevisionManual,
        boolean permiteReenvio
) {}
