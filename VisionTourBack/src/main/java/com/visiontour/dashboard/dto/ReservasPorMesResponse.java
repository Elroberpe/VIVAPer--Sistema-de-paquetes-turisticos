package com.visiontour.dashboard.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record ReservasPorMesResponse(
        int anio,
        List<ReservasMesResponse> meses,
        OffsetDateTime consultadoEn
) {
}