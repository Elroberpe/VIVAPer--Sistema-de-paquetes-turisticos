package com.visiontour.reporte.dto;

import com.visiontour.pago.enums.CuentaReceptora;
import com.visiontour.pago.enums.MetodoPago;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record FilaIngresoReporte(
        LocalDateTime fechaAprobacion,
        Long reservaId,
        String cliente,
        String paquete,
        LocalDate fechaSalida,
        MetodoPago metodoPago,
        CuentaReceptora cuentaReceptora,
        String referenciaOperacion,
        BigDecimal montoIngresado
) {}