package com.visiontour.paquete.dto;

import org.springframework.core.io.Resource;

/**
 * Respuesta binaria interna para servir la imagen principal de un paquete sin serializar como JSON.
 */
public record PaqueteImagenResponse(
        Resource archivo,
        String tipoMime
) {
}
