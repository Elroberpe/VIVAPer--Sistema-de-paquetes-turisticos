package com.visiontour.paquete.dto;

import com.visiontour.paquete.enums.EstadoSalida;
import java.time.LocalDate;

/**
 * Información de una salida programada con su disponibilidad calculada en tiempo real.
 */
public record SalidaProgramadaResponse(
        Long id,
        LocalDate fechaSalida,
        LocalDate fechaRetorno,
        int cuposTotales,
        int cuposDisponibles,
        EstadoSalida estado,
        boolean permiteReservar
) {
}
