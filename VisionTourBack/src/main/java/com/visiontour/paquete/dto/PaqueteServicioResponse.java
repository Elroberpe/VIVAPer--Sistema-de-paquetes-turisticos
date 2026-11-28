package com.visiontour.paquete.dto;

/**
 * Asociación proveedor-servicio expuesta en el detalle administrativo del paquete.
 */
public record PaqueteServicioResponse(
        Long proveedorServicioId,
        Long servicioId,
        String servicio,
        Long proveedorId,
        String proveedor
) {
}
