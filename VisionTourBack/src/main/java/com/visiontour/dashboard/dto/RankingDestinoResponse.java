package com.visiontour.dashboard.dto;

public record RankingDestinoResponse(
        Long destinoId,
        String nombre,
        Long cantidadReservas
) {
}
