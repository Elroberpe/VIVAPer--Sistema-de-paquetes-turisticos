package com.visiontour.reporte.dto;

import java.math.BigDecimal;

public record ResumenReservasReporte(
        long totalReservas,
        long totalViajeros,
        BigDecimal montoConfirmado
) {}