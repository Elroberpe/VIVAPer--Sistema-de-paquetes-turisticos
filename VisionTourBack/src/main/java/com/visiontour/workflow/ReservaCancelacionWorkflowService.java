package com.visiontour.workflow;

import com.visiontour.common.exception.AccesoDenegadoNegocioException;
import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.pago.entity.Pago;
import com.visiontour.pago.service.PagoService;
import com.visiontour.reserva.dto.CancelacionReservaResponse;
import com.visiontour.reserva.dto.CancelarReservaRequest;
import com.visiontour.reserva.dto.ResultadoCancelacion;
import com.visiontour.reserva.entity.Reserva;
import com.visiontour.reserva.port.DevolucionAperturaPort;
import com.visiontour.reserva.service.ReservaService;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Coordinador transaccional dedicado a #7 Cancelación de reserva (confirmadas y retenidas con abono).
 * Mantiene el orden estricto de bloqueos Salida -> Reserva -> Pago y se conecta a #8 vía DevolucionAperturaPort.
 */
@Service
public class ReservaCancelacionWorkflowService {

    private static final Logger log = LoggerFactory.getLogger(ReservaCancelacionWorkflowService.class);

    private final ReservaService reservaService;
    private final PagoService pagoService;
    private final Optional<DevolucionAperturaPort> devolucionAperturaPort;
    private final Clock clock;

    public ReservaCancelacionWorkflowService(
            ReservaService reservaService,
            PagoService pagoService,
            Optional<DevolucionAperturaPort> devolucionAperturaPort,
            Clock clock) {
        this.reservaService = reservaService;
        this.pagoService = pagoService;
        this.devolucionAperturaPort = devolucionAperturaPort == null ? Optional.empty() : devolucionAperturaPort;
        this.clock = clock;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CancelacionReservaResponse cancelar(Long reservaId, Long adminId, CancelarReservaRequest datos) {
        if (adminId == null) {
            throw new AccesoDenegadoNegocioException("Se requiere un administrador autenticado para cancelar la reserva.");
        }
        if (datos == null) {
            throw new SolicitudInvalidaException("Los datos de cancelación son obligatorios.");
        }

        // Orden estricto de bloqueos: Salida -> Reserva -> Pago.
        Reserva reserva = reservaService.bloquearParaOperacion(reservaId);
        Pago pago = pagoService.bloquearPago(reservaId);
        LocalDateTime ahora = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);

        // Si el módulo #8 está conectado, validamos que el pago no tenga ya una devolución asociada.
        devolucionAperturaPort.ifPresent(port -> port.validarSinDevolucionPrevia(pago.getId()));

        ResultadoCancelacion resultado = reservaService.cancelarReserva(
                reserva, adminId, datos.motivo(), datos.montoDevolucion(), ahora);

        // En retenidas no aprobadas pasamos el pago de EN_REVISION a RECHAZADO; un pago APROBADO nunca cambia.
        if (resultado.esRetenidaConAbono()) {
            pagoService.rechazarPagoPorCancelacionConDevolucion(pago, adminId, ahora);
        }

        if (resultado.requiereDevolucion()) {
            if (devolucionAperturaPort.isPresent()) {
                devolucionAperturaPort.get().crearPendiente(pago, resultado.montoDevuelto(), ahora);
            } else {
                log.warn("Reserva {} cancelada con devolución pendiente por S/ {}, pero DevolucionAperturaPort (#8) aún no está conectado.",
                        reserva.getId(), resultado.montoDevuelto());
            }
        }

        return new CancelacionReservaResponse(
                reserva.getId(),
                reserva.getEstado(),
                pago.getEstado(),
                resultado.resultadoCierre(),
                resultado.requiereDevolucion(),
                resultado.porcentajeAplicado(),
                resultado.montoDevuelto()
        );
    }
}
