package com.visiontour.dashboard.dto;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Respuesta anual de ingresos confirmados agrupados por los 12 meses del año.
 */
public record IngresosPorMesResponse(
        int anio,
        String moneda,
        List<IngresoMesResponse> meses,
        OffsetDateTime consultadoEn
) {
}
