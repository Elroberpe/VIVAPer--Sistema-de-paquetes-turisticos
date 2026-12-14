package com.visiontour.reporte.dto;

import com.visiontour.devolucion.enums.EstadoDevolucion;
import com.visiontour.pago.enums.CuentaReceptora;
import com.visiontour.pago.enums.MetodoPago;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record FilaDevolucionReporte(
        Long devolucionId,
        Long reservaId,
        String cliente,
        String paquete,
        EstadoDevolucion estado,
        LocalDateTime fechaSolicitud,
        LocalDateTime fechaDevolucion,
        MetodoPago metodoDevolucion,
        CuentaReceptora cuentaOrigen,
        String referenciaOperacion,
        BigDecimal montoDevuelto
) {}