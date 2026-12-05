package com.visiontour.reserva.dto;

/**
 * Disponibilidad calculada de una salida programada, compartida entre Reservas y Paquetes.
 */
public record DisponibilidadSalidaResponse(
        int cuposTotales,
        int cuposDisponibles,
        boolean permiteReservar
) {
}
