package com.visiontour.reserva.port;

import com.visiontour.pago.entity.Pago;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Contrato desacoplado de apertura y consulta mínima de devoluciones
 * consumido por el módulo de Reservas sin depender de implementaciones de #8 Devoluciones.
 */
public interface DevolucionAperturaPort {

    // Valida que el pago no tenga ya una devolución registrada (lanza 409 DEVOLUCION_YA_EXISTE).
    void validarSinDevolucionPrevia(Long pagoId);

    // Consulta de solo lectura para determinar si una reserva cancelada tiene devolución asociada.
    boolean existeParaReserva(Long reservaId);

    // Crea la devolución en estado PENDIENTE dentro de la misma transacción de cancelación.
    void crearPendiente(Pago pago, BigDecimal montoDevuelto, LocalDateTime ahora);
}
