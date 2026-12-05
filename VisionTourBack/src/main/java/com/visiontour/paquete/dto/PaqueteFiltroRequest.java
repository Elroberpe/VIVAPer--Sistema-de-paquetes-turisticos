package com.visiontour.paquete.dto;

import com.visiontour.paquete.enums.EstadoPaquete;

/**
 * Filtros para la consulta paginada administrativa de paquetes.
 */
public record PaqueteFiltroRequest(
        String buscar,
        Long destinoId,
        EstadoPaquete estado,
        Integer page,
        Integer size
) {
}
