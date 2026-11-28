package com.visiontour.pago.dto;

import org.springframework.core.io.Resource;

/**
 * Respuesta binaria interna para servir un comprobante privado sin exponer su ruta física.
 */
public record ComprobanteArchivoResponse(
        Resource archivo,
        String tipoMime
) {
}
