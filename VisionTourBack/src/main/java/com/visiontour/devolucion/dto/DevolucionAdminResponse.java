package com.visiontour.devolucion.dto;

import com.visiontour.devolucion.enums.EstadoDevolucion;
import com.visiontour.pago.enums.CuentaReceptora;
import com.visiontour.pago.enums.MetodoPago;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record DevolucionAdminResponse(
        Long id,
        Long reservaId,
        Long pagoId,
        EstadoDevolucion estado,
        BigDecimal montoDevuelto,
        LocalDateTime fechaSolicitud,
        MetodoPago metodoDevolucion,
        CuentaReceptora cuentaOrigen,
        String referenciaOperacion,
        String destinoDevolucion,
        Long procesadoPor,
        LocalDateTime fechaDevolucion,
        boolean tieneComprobante
) {}