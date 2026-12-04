package com.visiontour.pago.dto.response;

import java.util.List;

public record PagoHistorialResponse(
        List<ComprobanteHistorialResponse> versiones,
        MovimientoRegistradoResponse movimiento
) {}