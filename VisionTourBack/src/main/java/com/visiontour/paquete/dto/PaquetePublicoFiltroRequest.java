package com.visiontour.paquete.dto;

import java.math.BigDecimal;

/**
 * Filtros para el catálogo público paginado de paquetes publicados.
 */
public record PaquetePublicoFiltroRequest(
        String buscar,
        Long destinoId,
        BigDecimal precioMin,
        BigDecimal precioMax,
        Integer page,
        Integer size
) {
}
