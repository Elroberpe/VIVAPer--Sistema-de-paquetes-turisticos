package com.visiontour.reserva.dto;

import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.reserva.enums.EstadoReserva;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import com.visiontour.devolucion.enums.EstadoDevolucion;

/**
 * Resumen de reserva utilizado en listados paginados de cliente y administración.
 */
public record ReservaResumenResponse(
        Long id,
        String paqueteNombre,
        String paqueteImagen,
        String destinoNombre,
        String destinoUbicacion,
        LocalDate fechaSalida,
        int cantidadPersonas,
        BigDecimal precioTotal,
        EstadoReserva estadoReserva,
        EstadoPago estadoPago,
        LocalDateTime fechaReserva,
        boolean requiereRevisionManual,
        EstadoDevolucion estadoDevolucion
) {
}
