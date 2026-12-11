package com.visiontour.reserva.dto;

import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.pago.enums.MetodoPago;
import com.visiontour.paquete.dto.ItinerarioDiaResponse;
import com.visiontour.paquete.dto.ServicioIncluidoResponse;
import com.visiontour.reserva.enums.EstadoReserva;
import com.visiontour.reserva.enums.ResultadoCierre;
import com.visiontour.devolucion.dto.DevolucionResumenResponse;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Detalle completo de reserva devuelto al crear, consultar o retener.
 */
public record ReservaDetalleResponse(
        Long id,
        String paqueteNombre,
        String paqueteSubtitulo,
        String paqueteImagen,
        String destinoNombre,
        String destinoUbicacion,
        int duracionDias,
        int duracionNoches,
        LocalDate fechaSalida,
        LocalDate fechaRetorno,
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
        LocalDateTime fechaEnvioComprobante,
        LocalDateTime fechaVencimientoCorreccion,
        boolean reenvioUtilizado,
        String motivoObservacion,
        boolean permiteReenvio,
        ResultadoCierre resultadoCierre,
        List<ServicioIncluidoResponse> servicios,
        List<ItinerarioDiaResponse> itinerario,
        DetalleAdministrativoResponse detalleAdministrativo,
        DevolucionResumenResponse devolucion
) {
}
