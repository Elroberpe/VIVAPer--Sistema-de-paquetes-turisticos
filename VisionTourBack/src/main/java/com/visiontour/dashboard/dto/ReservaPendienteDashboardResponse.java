package com.visiontour.dashboard.dto;

import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.reserva.enums.EstadoReserva;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public record ReservaPendienteDashboardResponse(
        Long id,
        String cliente,
        String paquete,
        OffsetDateTime fechaReserva,
        LocalDate fechaSalida,
        int cantidadPersonas,
        BigDecimal importe,
        EstadoReserva estadoReserva,
        EstadoPago estadoPago,
        String tipoRevision
) {
}