package com.visiontour.pago.dto.response;

import com.visiontour.pago.enums.CuentaReceptora;

public record MovimientoRegistradoResponse(
        CuentaReceptora cuentaReceptora,
        String referenciaOperacion
) {}