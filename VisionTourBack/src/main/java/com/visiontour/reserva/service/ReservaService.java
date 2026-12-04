package com.visiontour.reserva.service;

import com.visiontour.reserva.entity.Reserva;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Contrato DV1, sección 3.1 del contrato v1.7. La implementación persistente
 * requiere Paquetes/Salidas reales; esta interfaz sola no registra un bean.
 */
public interface ReservaService {
    void bloquearSalidaParaCreacion(Long salidaId);
    Reserva bloquearParaOperacion(Long reservaId);
    Reserva crearPendiente(Long clienteId, Long salidaId, int personas,
            BigDecimal precioConsultado, LocalDateTime ahora);
    void confirmarReserva(Reserva r, Long adminId, boolean excepcional,
            String motivo, LocalDateTime ahora);
    void observarReserva(Reserva r, Long adminId, boolean retener,
            String motivo, LocalDateTime ahora);
    void validarReenvio(Reserva r, Long clienteId, LocalDateTime ahora);
    void registrarReenvio(Reserva r);
    void retenerReserva(Reserva r, Long actorId, String motivo, LocalDateTime ahora);
    void cancelarSinAbono(Reserva r, Long adminId, String motivo, LocalDateTime ahora);
    void procesarLimites(Long reservaId);
    void verificarAcceso(Long reservaId, Long actorId, boolean esAdmin);
}
