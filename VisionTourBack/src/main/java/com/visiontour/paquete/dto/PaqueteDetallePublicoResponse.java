package com.visiontour.paquete.dto;

import com.visiontour.paquete.enums.EstadoPaquete;
import java.math.BigDecimal;
import java.util.List;

/**
 * Detalle público de un paquete turístico (sin exponer datos internos ni proveedores).
 */
public record PaqueteDetallePublicoResponse(
        Long id,
        String destino,
        String nombre,
        String subtitulo,
        String descripcion,
        BigDecimal precio,
        int duracionDias,
        int duracionNoches,
        String imagenPrincipal,
        EstadoPaquete estado,
        List<ServicioIncluidoResponse> servicios,
        List<ItinerarioDiaResponse> itinerario,
        List<SalidaProgramadaResponse> salidas
) {
}
