package com.visiontour.paquete.dto;

import com.visiontour.paquete.enums.EstadoPaquete;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Detalle completo de paquete para el panel administrativo.
 */
public record PaqueteDetalleResponse(
        Long id,
        Long destinoId,
        String destino,
        String nombre,
        String subtitulo,
        String descripcion,
        BigDecimal precio,
        int duracionDias,
        int duracionNoches,
        String imagenPrincipal,
        EstadoPaquete estado,
        LocalDateTime fechaCreacion,
        List<PaqueteServicioResponse> servicios,
        List<ItinerarioDiaResponse> itinerario,
        List<SalidaProgramadaResponse> salidas,
        boolean tieneReservas
) {
}
