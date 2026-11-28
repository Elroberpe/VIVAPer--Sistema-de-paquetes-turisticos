package com.visiontour.pago.dto;

import com.visiontour.pago.enums.EstadoComprobante;
import com.visiontour.pago.enums.MetodoPago;
import java.time.LocalDateTime;

/**
 * Registro histórico de una versión de comprobante (solo visible para ADMIN).
 */
public record ComprobanteHistorialResponse(
        int numeroVersion,
        MetodoPago metodoPago,
        EstadoComprobante estado,
        LocalDateTime fechaEnvio,
        Long revisadoPor,
        LocalDateTime fechaRevision,
        String motivoRechazo
) {
}
