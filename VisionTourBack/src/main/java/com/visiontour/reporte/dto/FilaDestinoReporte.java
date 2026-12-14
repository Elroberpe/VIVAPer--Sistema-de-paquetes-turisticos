package com.visiontour.reporte.dto;

import java.math.BigDecimal;

public record FilaDestinoReporte(
        Long destinoId,
        String destino,
        String ubicacion,
        long paquetesPublicados,
        long reservasConfirmadas,
        long viajerosConfirmados,
        BigDecimal ingresosGenerados,
        BigDecimal participacionPorcentaje
) {}