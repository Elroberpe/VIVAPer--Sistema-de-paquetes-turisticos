package com.visiontour.reserva.dto;

public record DisponibilidadSalidaResponse(
        int cuposTotales,
        int cuposDisponibles,
        boolean permiteReservar
) {}
