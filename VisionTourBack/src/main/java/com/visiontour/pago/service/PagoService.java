package com.visiontour.pago.service;

import com.visiontour.pago.dto.ComprobanteArchivoResponse;
import com.visiontour.pago.dto.MovimientoVerificadoRequest;
import com.visiontour.pago.dto.PagoHistorialResponse;
import com.visiontour.pago.dto.PagoResumenResponse;
import com.visiontour.pago.dto.ResolverPagoRequest;
import com.visiontour.pago.entity.Pago;
import com.visiontour.pago.enums.MetodoPago;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Map;
import org.springframework.web.multipart.MultipartFile;

/**
 * Contrato Java del módulo de Pagos consumido por el coordinador, consultas de reserva y lectura de comprobantes.
 */
public interface PagoService {

    void registrarPagoInicial(Long reservaId, MetodoPago metodo, MultipartFile archivo, LocalDateTime ahora);

    Pago bloquearPago(Long reservaId);

    void aprobarPago(Pago p, int numeroVersion, BigDecimal precioTotal,
                     MovimientoVerificadoRequest movimiento, Long adminId, LocalDateTime ahora);

    void observarPago(Pago p, int numeroVersion, String motivo, Long adminId, LocalDateTime ahora);

    void reemplazarComprobante(Pago p, MetodoPago metodo, MultipartFile archivo, LocalDateTime ahora);

    void resolverPago(Pago p, ResolverPagoRequest datos, BigDecimal precioTotal,
                      Long adminId, LocalDateTime ahora);

    void rechazarPagoPorCancelacionConDevolucion(Pago p, Long adminId, LocalDateTime ahora);

    PagoResumenResponse obtenerResumen(Long reservaId);

    Map<Long, PagoResumenResponse> obtenerResumenes(Collection<Long> reservaIds);

    PagoHistorialResponse obtenerHistorial(Long reservaId);

    ComprobanteArchivoResponse obtenerComprobante(Long reservaId, Integer numeroVersion, boolean esAdmin);
}
