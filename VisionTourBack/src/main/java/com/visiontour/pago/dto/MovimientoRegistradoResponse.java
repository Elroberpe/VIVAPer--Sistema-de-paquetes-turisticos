package com.visiontour.pago.dto;

import com.visiontour.pago.enums.CuentaReceptora;

/**
 * Datos del abono verificado en cuenta receptora cuando el pago fue aprobado.
 */
public record MovimientoRegistradoResponse(
        CuentaReceptora cuentaReceptora,
        String referenciaOperacion
) {
}
