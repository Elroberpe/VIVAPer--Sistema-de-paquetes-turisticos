package com.visiontour.reserva.dto;

import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.pago.enums.MetodoPago;
import com.visiontour.reserva.enums.EstadoReserva;
import com.visiontour.reserva.enums.ResultadoCierre;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Detalle completo de reserva devuelto al crear, consultar o retener.
 */
public record ReservaDetalleResponse(
        Long id,
        String paqueteNombre,
        LocalDate fechaSalida,
        int cantidadPersonas,
        BigDecimal precioTotal,
        EstadoReserva estadoReserva,
        EstadoPago estadoPago,
        LocalDateTime fechaReserva,
        boolean requiereRevisionManual,
        Long salidaId,
        BigDecimal precioUnitario,
        MetodoPago metodoPago,
        int numeroVersion,
        LocalDateTime fechaVencimientoCorreccion,
        boolean reenvioUtilizado,
        String motivoObservacion,
        boolean permiteReenvio,
        ResultadoCierre resultadoCierre,
        DetalleAdministrativoResponse detalleAdministrativo
) {
}
