package com.visiontour.paquete.dto;

/**
 * Servicio único incluido en un paquete para vista pública (sin datos de proveedores).
 */
public record ServicioIncluidoResponse(
        Long id,
        String nombre
) {
}
