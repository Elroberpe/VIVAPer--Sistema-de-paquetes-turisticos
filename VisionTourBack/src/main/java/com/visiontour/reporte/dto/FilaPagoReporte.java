package com.visiontour.reporte.dto;

import com.visiontour.pago.enums.CuentaReceptora;
import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.pago.enums.MetodoPago;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record FilaPagoReporte(
        Long pagoId,
        Long reservaId,
        String cliente,
        String paquete,
        BigDecimal montoReserva,
        MetodoPago metodoPago,
        int numeroVersion,
        EstadoPago estadoPago,
        LocalDateTime fechaEnvio,
        LocalDateTime fechaRevision,
        CuentaReceptora cuentaReceptora,
        String referenciaOperacion,
        String motivoRechazo
) {}