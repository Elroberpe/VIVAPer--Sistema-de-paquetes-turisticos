package com.visiontour.reporte.dto;

import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.reserva.enums.EstadoReserva;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record FilaReservaReporte(
        Long reservaId,
        LocalDateTime fechaReserva,
        String cliente,
        String paquete,
        String destino,
        LocalDate fechaSalida,
        int cantidadPersonas,
        BigDecimal precioTotal,
        EstadoReserva estadoReserva,
        EstadoPago estadoPago
) {}