package com.visiontour.paquete.dto;

import java.util.List;

/**
 * Respuesta paginada de paquetes para consultas administrativas y públicas.
 */
public record PaquetesPaginaResponse(
        List<PaqueteResumenResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
}
