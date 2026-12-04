package com.visiontour.pago.dto.response;

import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.pago.enums.MetodoPago;

import java.time.LocalDateTime;

public record PagoResumenResponse(
        Long id,
        MetodoPago metodoPago,
        EstadoPago estadoPago,
        LocalDateTime fechaEnvio,
        int numeroVersion,
        String motivoObservacion
) {}