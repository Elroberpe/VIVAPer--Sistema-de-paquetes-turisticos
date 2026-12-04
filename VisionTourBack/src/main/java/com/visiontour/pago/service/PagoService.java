
package com.visiontour.pago.service;

import com.visiontour.pago.dto.request.MovimientoVerificadoRequest;
import com.visiontour.pago.dto.request.ResolverPagoRequest;
import com.visiontour.pago.dto.response.ComprobanteArchivoResponse;
import com.visiontour.pago.dto.response.PagoHistorialResponse;
import com.visiontour.pago.dto.response.PagoResumenResponse;
import com.visiontour.pago.entity.Pago;
import com.visiontour.pago.enums.MetodoPago;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Map;

public interface PagoService {

    void registrarPagoInicial(
            Long reservaId,
            MetodoPago metodo,
            MultipartFile archivo,
            LocalDateTime ahora
    );

    Pago bloquearPago(Long reservaId);

    void aprobarPago(
            Pago pago,
            int numeroVersion,
            BigDecimal precioTotal,
            MovimientoVerificadoRequest movimiento,
            Long adminId,
            LocalDateTime ahora
    );

    void observarPago(
            Pago pago,
            int numeroVersion,
            String motivo,
            Long adminId,
            LocalDateTime ahora
    );

    void reemplazarComprobante(
            Pago pago,
            MetodoPago metodo,
            MultipartFile archivo,
            LocalDateTime ahora
    );

    void resolverPago(
            Pago pago,
            ResolverPagoRequest datos,
            BigDecimal precioTotal,
            Long adminId,
            LocalDateTime ahora
    );

    PagoResumenResponse obtenerResumen(Long reservaId);

    Map<Long, PagoResumenResponse> obtenerResumenes(
            Collection<Long> reservaIds
    );

    PagoHistorialResponse obtenerHistorial(Long reservaId);

    ComprobanteArchivoResponse obtenerComprobante(
            Long reservaId,
            Integer numeroVersion,
            boolean esAdmin
    );
}
