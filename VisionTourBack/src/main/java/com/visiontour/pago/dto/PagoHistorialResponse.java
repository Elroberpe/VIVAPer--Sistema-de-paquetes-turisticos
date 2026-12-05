package com.visiontour.pago.dto;

import java.util.List;

/**
 * Historial financiero completo de versiones de comprobantes y movimiento aprobado.
 */
public record PagoHistorialResponse(
        List<ComprobanteHistorialResponse> versiones,
        MovimientoRegistradoResponse movimiento
) {
}
