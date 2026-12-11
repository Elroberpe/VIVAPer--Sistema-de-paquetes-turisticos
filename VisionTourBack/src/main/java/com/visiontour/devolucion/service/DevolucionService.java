package com.visiontour.devolucion.service;

import com.visiontour.devolucion.dto.CompletarDevolucionRequest;
import com.visiontour.devolucion.dto.DevolucionAdminResponse;
import com.visiontour.devolucion.dto.DevolucionResumenResponse;
import com.visiontour.devolucion.entity.PagoDevolucion;
import com.visiontour.devolucion.enums.EstadoDevolucion;
import com.visiontour.pago.dto.ComprobanteArchivoResponse;
import com.visiontour.pago.entity.Pago;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Map;

public interface DevolucionService {

    void validarSinDevolucionPrevia(Long pagoId);

    PagoDevolucion crearPendiente(
            Pago pago,
            BigDecimal montoDevuelto,
            LocalDateTime ahora
    );

    DevolucionAdminResponse completar(
            Pago pago,
            CompletarDevolucionRequest datos,
            MultipartFile comprobante,
            Long adminId,
            LocalDateTime ahora
    );

    DevolucionResumenResponse obtenerResumenParaCliente(
            Long reservaId
    );

    DevolucionAdminResponse obtenerDetalleAdmin(
            Long reservaId
    );

    Map<Long, EstadoDevolucion> obtenerEstadosPorReservaIds(
            Collection<Long> reservaIds
    );

    ComprobanteArchivoResponse obtenerComprobante(
            Long reservaId
    );
}