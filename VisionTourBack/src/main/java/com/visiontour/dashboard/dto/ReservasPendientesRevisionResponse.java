package com.visiontour.dashboard.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record ReservasPendientesRevisionResponse(
        int total,
        List<ReservaPendienteDashboardResponse> reservas,
        OffsetDateTime consultadoEn
) {
}