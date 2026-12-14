package com.visiontour.reporte.dto;

import com.visiontour.paquete.enums.EstadoPaquete;

import java.math.BigDecimal;

public record FilaPaqueteReporte(
        Long paqueteId,
        String paquete,
        String destino,
        EstadoPaquete estadoActual,
        BigDecimal precioActual,
        long reservasConfirmadas,
        long viajerosConfirmados,
        long canceladasOVencidas,
        BigDecimal ingresosGenerados
) {}