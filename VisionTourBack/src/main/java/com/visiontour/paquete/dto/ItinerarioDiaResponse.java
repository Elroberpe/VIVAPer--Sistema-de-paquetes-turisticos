package com.visiontour.paquete.dto;

/**
 * Día del itinerario expuesto en el detalle de un paquete turístico.
 */
public record ItinerarioDiaResponse(
        int numeroDia,
        String descripcion
) {
}
