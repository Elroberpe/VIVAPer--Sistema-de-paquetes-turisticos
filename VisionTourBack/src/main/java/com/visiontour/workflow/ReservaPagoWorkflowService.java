package com.visiontour.workflow;

import com.visiontour.common.exception.AccesoDenegadoNegocioException;
import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.pago.dto.AprobarPagoRequest;
import com.visiontour.pago.dto.ObservarPagoRequest;
import com.visiontour.pago.dto.PagoRevisionResponse;
import com.visiontour.pago.dto.PagoResumenResponse;
import com.visiontour.pago.dto.ResolverPagoRequest;
import com.visiontour.pago.entity.Pago;
import com.visiontour.pago.enums.DecisionResolucion;
import com.visiontour.pago.enums.MetodoPago;
import com.visiontour.pago.service.PagoService;
import com.visiontour.reserva.dto.CrearReservaRequest;
import com.visiontour.reserva.dto.IndicadoresReserva;
import com.visiontour.reserva.dto.ReservaDetalleResponse;
import com.visiontour.reserva.entity.Reserva;
import com.visiontour.reserva.service.ReservaConsultaService;
import com.visiontour.reserva.service.ReservaService;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import com.visiontour.devolucion.dto.CompletarDevolucionRequest;
import com.visiontour.devolucion.dto.DevolucionAdminResponse;
import com.visiontour.devolucion.service.DevolucionService;
/**
 * Coordinador transaccional único de las cinco operaciones de escritura que modifican Reservas y Pagos.
 */
@Service
public class ReservaPagoWorkflowService {

    private final ReservaService reservaService;
    private final PagoService pagoService;
    private final ReservaConsultaService reservaConsultaService;
    private final Clock clock;
    private final DevolucionService devolucionService;

    public ReservaPagoWorkflowService(
            ReservaService reservaService,
            PagoService pagoService,
            ReservaConsultaService reservaConsultaService,
            Clock clock,
            DevolucionService devolucionService
    ) {
        this.reservaService = reservaService;
        this.pagoService = pagoService;
        this.reservaConsultaService = reservaConsultaService;
        this.clock = clock;
        this.devolucionService = devolucionService;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ReservaDetalleResponse crear(Long clienteId, CrearReservaRequest datos, MultipartFile comprobante) {
        if (clienteId == null) {
            throw new AccesoDenegadoNegocioException("Se requiere un cliente autenticado para crear la reserva.");
        }
        if (datos == null) {
            throw new SolicitudInvalidaException("Los datos de la reserva son obligatorios.");
        }
        if (comprobante == null) {
            throw new SolicitudInvalidaException("El comprobante de pago es obligatorio.");
        }

        // Bloqueamos Paquete -> Salida antes de capturar la hora actual y validar cupos/precio.
        reservaService.bloquearSalidaParaCreacion(datos.salidaId());
        LocalDateTime ahora = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);

        Reserva reserva = reservaService.crearPendiente(
                clienteId,
                datos.salidaId(),
                datos.cantidadPersonas(),
                datos.precioUnitarioConsultado(),
                ahora);
        pagoService.registrarPagoInicial(reserva.getId(), datos.metodoPago(), comprobante, ahora);

        return reservaConsultaService.construirDetalle(reserva, clienteId, false, ahora);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PagoRevisionResponse aprobar(Long reservaId, Long adminId, AprobarPagoRequest datos) {
        if (adminId == null) {
            throw new AccesoDenegadoNegocioException("Se requiere un administrador autenticado para aprobar el pago.");
        }
        if (datos == null || datos.numeroVersion() == null || datos.movimiento() == null) {
            throw new SolicitudInvalidaException("Los datos de aprobación del pago son obligatorios.");
        }

        // Orden estricto de bloqueos: Salida -> Reserva -> Pago -> Comprobante.
        Reserva reserva = reservaService.bloquearParaOperacion(reservaId);
        Pago pago = pagoService.bloquearPago(reservaId);
        LocalDateTime ahora = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);

        pagoService.aprobarPago(pago, datos.numeroVersion(), reserva.getPrecioTotal(),
                datos.movimiento(), adminId, ahora);
        reservaService.confirmarReserva(reserva, adminId, false, null, ahora);

        return construirRevision(reserva, adminId, true, ahora);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PagoRevisionResponse observar(Long reservaId, Long adminId, ObservarPagoRequest datos) {
        if (adminId == null) {
            throw new AccesoDenegadoNegocioException("Se requiere un administrador autenticado para observar el pago.");
        }
        if (datos == null || datos.numeroVersion() == null) {
            throw new SolicitudInvalidaException("Los datos de observación del pago son obligatorios.");
        }

        Reserva reserva = reservaService.bloquearParaOperacion(reservaId);
        Pago pago = pagoService.bloquearPago(reservaId);
        LocalDateTime ahora = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);

        pagoService.observarPago(pago, datos.numeroVersion(), datos.motivo(), adminId, ahora);
        reservaService.observarReserva(reserva, adminId, datos.requiereRevisionManual(), datos.motivo(), ahora);

        return construirRevision(reserva, adminId, true, ahora);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PagoRevisionResponse reenviar(Long reservaId, Long clienteId, MetodoPago metodo, MultipartFile comprobante) {
        if (clienteId == null) {
            throw new AccesoDenegadoNegocioException("Se requiere un cliente autenticado para reenviar el comprobante.");
        }
        if (metodo == null || comprobante == null) {
            throw new SolicitudInvalidaException("El método de pago y el comprobante son obligatorios.");
        }

        Reserva reserva = reservaService.bloquearParaOperacion(reservaId);
        Pago pago = pagoService.bloquearPago(reservaId);
        LocalDateTime ahora = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);

        // Validamos elegibilidad de reenvío en Reservas antes de escribir el archivo en almacenamiento.
        reservaService.validarReenvio(reserva, clienteId, ahora);
        pagoService.reemplazarComprobante(pago, metodo, comprobante, ahora);
        reservaService.registrarReenvio(reserva);

        return construirRevision(reserva, clienteId, false, ahora);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PagoRevisionResponse resolver(Long reservaId, Long adminId, ResolverPagoRequest datos) {
        if (adminId == null) {
            throw new AccesoDenegadoNegocioException("Se requiere un administrador autenticado para resolver la reserva.");
        }
        if (datos == null || datos.decision() == null || datos.numeroVersion() == null) {
            throw new SolicitudInvalidaException("Los datos de resolución son obligatorios.");
        }

        Reserva reserva = reservaService.bloquearParaOperacion(reservaId);
        Pago pago = pagoService.bloquearPago(reservaId);
        LocalDateTime ahora = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);

        pagoService.resolverPago(pago, datos, reserva.getPrecioTotal(), adminId, ahora);
        if (datos.decision() == DecisionResolucion.CONFIRMAR) {
            reservaService.confirmarReserva(reserva, adminId, true, datos.motivo(), ahora);
        } else {
            reservaService.cancelarSinAbono(reserva, adminId, datos.motivo(), ahora);
        }

        return construirRevision(reserva, adminId, true, ahora);
    }

    private PagoRevisionResponse construirRevision(Reserva reserva, Long actorId,
                                                 boolean esAdmin, LocalDateTime ahora) {
        PagoResumenResponse pago = pagoService.obtenerResumen(reserva.getId());
        if (pago == null) {
            throw new IllegalStateException(
                    "Inconsistencia interna: la reserva " + reserva.getId() + " no tiene pago asociado.");
        }
        IndicadoresReserva indicadores = reservaConsultaService.calcularIndicadores(
                reserva, pago, actorId, esAdmin, ahora);
        return new PagoRevisionResponse(
                reserva.getId(),
                reserva.getEstado(),
                pago.estadoPago(),
                pago.metodoPago(),
                pago.numeroVersion(),
                indicadores.fechaVencimientoCorreccion(),
                indicadores.reenvioUtilizado(),
                indicadores.requiereRevisionManual(),
                indicadores.permiteReenvio()
        );
    }
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DevolucionAdminResponse completarDevolucion(
            Long reservaId,
            Long adminId,
            CompletarDevolucionRequest datos,
            MultipartFile comprobante
    ) {
        if (adminId == null) {
            throw new AccesoDenegadoNegocioException(
                    "Se requiere un administrador autenticado."
            );
        }

        if (datos == null || comprobante == null) {
            throw new SolicitudInvalidaException(
                    "Los datos y el comprobante son obligatorios."
            );
        }

        Reserva reserva =
                reservaService.bloquearParaOperacion(reservaId);

        Pago pago = pagoService.bloquearPago(reservaId);

        LocalDateTime ahora = LocalDateTime.now(clock)
                .truncatedTo(ChronoUnit.SECONDS);

        DevolucionAdminResponse respuesta =
                devolucionService.completar(
                        pago, datos, comprobante, adminId, ahora
                );

        reservaService.registrarDecisionDevolucion(
                reserva, adminId, datos.observacion(), ahora
        );

        return respuesta;
    }
}
