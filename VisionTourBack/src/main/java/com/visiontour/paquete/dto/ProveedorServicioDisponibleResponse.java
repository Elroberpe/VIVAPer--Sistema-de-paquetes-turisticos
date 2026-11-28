package com.visiontour.paquete.dto;

/**
 * Asociación activa proveedor-servicio elegible al crear nuevos paquetes turísticos.
 */
public record ProveedorServicioDisponibleResponse(
        Long proveedorServicioId,
        Long proveedorId,
        String proveedor,
        Long servicioId,
        String servicio
) {
}
