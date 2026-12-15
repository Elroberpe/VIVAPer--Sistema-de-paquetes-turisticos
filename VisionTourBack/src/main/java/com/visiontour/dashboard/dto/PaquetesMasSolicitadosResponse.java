package com.visiontour.dashboard.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record PaquetesMasSolicitadosResponse(
        int anio,
        int mes,
        List<RankingPaqueteResponse> resultados,
        OffsetDateTime consultadoEn
) {
}
