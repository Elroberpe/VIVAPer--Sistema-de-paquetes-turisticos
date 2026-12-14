package com.visiontour.dashboard.dto;

public record RankingPaqueteResponse(
        Long paqueteId,
        String nombre,
        Long cantidadReservas
) {
}
