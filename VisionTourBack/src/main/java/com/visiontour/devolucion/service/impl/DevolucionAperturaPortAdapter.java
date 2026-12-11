package com.visiontour.devolucion.service.impl;

import com.visiontour.devolucion.repository.PagoDevolucionRepository;
import com.visiontour.devolucion.service.DevolucionService;
import com.visiontour.pago.entity.Pago;
import com.visiontour.reserva.port.DevolucionAperturaPort;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Adaptador que conecta el contrato desacoplado DevolucionAperturaPort (módulo Reservas)
 * con la implementación real del módulo Devoluciones (#8).
 */
@Component
public class DevolucionAperturaPortAdapter implements DevolucionAperturaPort {

    private final DevolucionService devolucionService;
    private final PagoDevolucionRepository pagoDevolucionRepository;

    public DevolucionAperturaPortAdapter(
            DevolucionService devolucionService,
            PagoDevolucionRepository pagoDevolucionRepository) {
        this.devolucionService = devolucionService;
        this.pagoDevolucionRepository = pagoDevolucionRepository;
    }

    @Override
    public void validarSinDevolucionPrevia(Long pagoId) {
        devolucionService.validarSinDevolucionPrevia(pagoId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existeParaReserva(Long reservaId) {
        if (reservaId == null) {
            return false;
        }
        return pagoDevolucionRepository.findByPagoReservaId(reservaId).isPresent();
    }

    @Override
    public void crearPendiente(Pago pago, BigDecimal montoDevuelto, LocalDateTime ahora) {
        devolucionService.crearPendiente(pago, montoDevuelto, ahora);
    }
}
