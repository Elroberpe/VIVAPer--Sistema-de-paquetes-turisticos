package com.visiontour.pago.dto.response;

import org.springframework.core.io.Resource;

public record ComprobanteArchivoResponse(
        Resource archivo,
        String tipoMime
) {}