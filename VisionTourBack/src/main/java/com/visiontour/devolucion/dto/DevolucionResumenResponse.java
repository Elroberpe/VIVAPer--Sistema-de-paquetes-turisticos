package com.visiontour.devolucion.dto;

import com.visiontour.devolucion.enums.EstadoDevolucion;
import com.visiontour.pago.enums.MetodoPago;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record DevolucionResumenResponse(
        Long id,
        EstadoDevolucion estado,
        BigDecimal montoDevuelto,
        MetodoPago metodoDevolucion,
        String destinoDevolucion,
        LocalDateTime fechaDevolucion,
        boolean tieneComprobante
) {}