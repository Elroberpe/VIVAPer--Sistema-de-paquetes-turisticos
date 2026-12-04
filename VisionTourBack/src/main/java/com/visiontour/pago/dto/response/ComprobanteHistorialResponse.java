package com.visiontour.pago.dto.response;

import com.visiontour.pago.enums.EstadoComprobante;
import com.visiontour.pago.enums.MetodoPago;

import java.time.LocalDateTime;

public record ComprobanteHistorialResponse(
        int numeroVersion,
        MetodoPago metodoPago,
        EstadoComprobante estado,
        LocalDateTime fechaEnvio,
        Long revisadoPor,
        LocalDateTime fechaRevision,
        String motivoRechazo
) {}