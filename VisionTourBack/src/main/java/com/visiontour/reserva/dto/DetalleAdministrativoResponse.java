package com.visiontour.reserva.dto;

import com.visiontour.pago.dto.PagoHistorialResponse;
import com.visiontour.devolucion.dto.DevolucionAdminResponse;
import java.util.List;


/**
 * Sección administrativa del detalle de reserva (siempre null para el rol CLIENTE).
 */
public record DetalleAdministrativoResponse(
        Long clienteId,
        String motivoRetencion,
        List<ReservaDecisionResponse> decisiones,
        PagoHistorialResponse historialPago,
        DevolucionAdminResponse devolucionAdmin
) {
}
