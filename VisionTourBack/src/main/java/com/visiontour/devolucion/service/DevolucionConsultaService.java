package com.visiontour.devolucion.service;

import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.pago.dto.ComprobanteArchivoResponse;
import com.visiontour.reserva.service.ReservaService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DevolucionConsultaService {

    private final ReservaService reservaService;
    private final DevolucionService devolucionService;

    @Transactional(
            readOnly = true,
            isolation = Isolation.REPEATABLE_READ
    )
    public ComprobanteArchivoResponse obtenerComprobante(
            Long reservaId,
            Long actorId,
            boolean esAdmin
    ) {
        if (reservaId == null || reservaId <= 0 || actorId == null) {
            throw new SolicitudInvalidaException(
                    "Los identificadores de reserva y actor son obligatorios."
            );
        }

        reservaService.verificarAcceso(reservaId, actorId, esAdmin);

        return devolucionService.obtenerComprobante(reservaId);
    }
}