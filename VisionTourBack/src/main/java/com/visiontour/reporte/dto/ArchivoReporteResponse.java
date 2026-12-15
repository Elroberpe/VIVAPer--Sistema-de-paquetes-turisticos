package com.visiontour.reporte.dto;

public record ArchivoReporteResponse(
        byte[] contenido,
        String tipoMime,
        String nombreArchivo
) {}