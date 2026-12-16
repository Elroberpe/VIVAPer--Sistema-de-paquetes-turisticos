package com.visiontour.dashboard.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record DestinosMasSolicitadosResponse(
        int anio,
        int mes,
        List<RankingDestinoResponse> resultados,
        OffsetDateTime consultadoEn
) {
}
