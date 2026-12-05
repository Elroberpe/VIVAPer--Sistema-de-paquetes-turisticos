package com.visiontour.paquete.dto;

import com.visiontour.paquete.enums.EstadoPaquete;
import java.math.BigDecimal;

/**
 * Resumen de paquete turístico utilizado en listados administrativos y públicos.
 */
public record PaqueteResumenResponse(
        Long id,
        String nombre,
        String subtitulo,
        String destino,
        BigDecimal precio,
        int duracionDias,
        int duracionNoches,
        String imagenPrincipal,
        EstadoPaquete estado
) {
}
