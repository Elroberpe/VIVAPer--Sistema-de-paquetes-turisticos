package com.visiontour.pago.service;

import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.pago.dto.ComprobanteArchivoResponse;
import com.visiontour.reserva.service.ReservaService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Punto de entrada de lectura consistente para descargar o visualizar comprobantes privados.
 */
@Service
@RequiredArgsConstructor
public class ComprobanteConsultaService {

    private final ReservaService reservaService;
    private final PagoService pagoService;

    /**
     * Verifica la autorización del actor sobre la reserva y devuelve el comprobante solicitado
     * bajo una lectura consistente REPEATABLE_READ.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ComprobanteArchivoResponse obtener(Long reservaId, Long actorId, boolean esAdmin, Integer numeroVersion) {
        if (reservaId == null || reservaId <= 0 || actorId == null) {
            throw new SolicitudInvalidaException("Los identificadores de reserva y actor son obligatorios.");
        }
        if (numeroVersion != null && numeroVersion != 1 && numeroVersion != 2) {
            throw new SolicitudInvalidaException("El número de versión debe ser 1 o 2.");
        }

        reservaService.verificarAcceso(reservaId, actorId, esAdmin);
        return pagoService.obtenerComprobante(reservaId, numeroVersion, esAdmin);
    }
}
