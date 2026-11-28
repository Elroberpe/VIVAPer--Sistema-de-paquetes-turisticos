package com.visiontour.reserva.dto;

import java.util.List;

/**
 * Respuesta paginada de reservas para listados propios y administrativos.
 */
public record ReservasPaginaResponse(
        List<ReservaResumenResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
}
