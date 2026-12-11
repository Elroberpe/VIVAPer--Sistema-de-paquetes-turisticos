package com.visiontour.devolucion.service.impl;

import com.visiontour.common.exception.ConflictoNegocioException;
import com.visiontour.common.exception.RecursoNoEncontradoException;
import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.devolucion.dto.CompletarDevolucionRequest;
import com.visiontour.devolucion.dto.DevolucionAdminResponse;
import com.visiontour.devolucion.dto.DevolucionResumenResponse;
import com.visiontour.devolucion.entity.PagoDevolucion;
import com.visiontour.devolucion.enums.EstadoDevolucion;
import com.visiontour.devolucion.repository.PagoDevolucionRepository;
import com.visiontour.devolucion.service.DevolucionService;
import com.visiontour.devolucion.service.DevolucionStorageService;
import com.visiontour.pago.dto.ComprobanteArchivoResponse;
import com.visiontour.pago.entity.Pago;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DevolucionServiceImpl implements DevolucionService {

    private final PagoDevolucionRepository devolucionRepository;
    private final DevolucionStorageService storageService;

    @Override
    @Transactional(readOnly = true)
    public void validarSinDevolucionPrevia(Long pagoId) {
        if (devolucionRepository.existsByPagoId(pagoId)) {
            throw new ConflictoNegocioException(
                    "DEVOLUCION_YA_EXISTE",
                    "Ya existe una devolución registrada para esta reserva."
            );
        }
    }

    @Override
    @Transactional
    public PagoDevolucion crearPendiente(
            Pago pago,
            BigDecimal montoDevuelto,
            LocalDateTime ahora
    ) {
        if (pago == null || pago.getId() == null || ahora == null) {
            throw new SolicitudInvalidaException(
                    "Los datos de la devolución son obligatorios."
            );
        }

        if (montoDevuelto == null
                || montoDevuelto.signum() <= 0
                || montoDevuelto.scale() > 2
                || montoDevuelto.compareTo(
                new BigDecimal("9999999999.99")) > 0) {

            throw new SolicitudInvalidaException(
                    "El monto devuelto debe ser positivo y tener como máximo dos decimales."
            );
        }

        validarSinDevolucionPrevia(pago.getId());

        PagoDevolucion devolucion = new PagoDevolucion();
        devolucion.setPago(pago);
        devolucion.setEstado(EstadoDevolucion.PENDIENTE);
        devolucion.setMontoDevuelto(montoDevuelto);
        devolucion.setFechaSolicitud(
                ahora.truncatedTo(ChronoUnit.SECONDS)
        );

        return devolucionRepository.save(devolucion);
    }

    @Override
    @Transactional
    public DevolucionAdminResponse completar(
            Pago pago,
            CompletarDevolucionRequest datos,
            MultipartFile comprobante,
            Long adminId,
            LocalDateTime ahora
    ) {
        if (pago == null || pago.getId() == null
                || datos == null || adminId == null || ahora == null) {
            throw new SolicitudInvalidaException(
                    "Los datos para completar la devolución son obligatorios."
            );
        }

        PagoDevolucion devolucion =
                devolucionRepository.findByPagoIdForUpdate(pago.getId())
                        .orElseThrow(() -> new RecursoNoEncontradoException(
                                "No existe una devolución para esta reserva."
                        ));

        if (devolucion.getEstado() == EstadoDevolucion.COMPLETADA) {
            throw new ConflictoNegocioException(
                    "DEVOLUCION_YA_COMPLETADA",
                    "La devolución ya fue completada."
            );
        }

        if (datos.metodoDevolucion() == null
                || datos.cuentaOrigen() == null
                || datos.referenciaOperacion() == null
                || datos.referenciaOperacion().isBlank()
                || datos.referenciaOperacion().length() > 100) {

            throw new SolicitudInvalidaException(
                    "Los datos del movimiento bancario son inválidos."
            );
        }

        String referencia = datos.referenciaOperacion().trim();

        String destino = normalizarOpcional(
                datos.destinoDevolucion(), 120
        );

        normalizarOpcional(datos.observacion(), 500);

        if (devolucionRepository
                .existsByCuentaOrigenAndReferenciaOperacion(
                        datos.cuentaOrigen(), referencia)) {

            throw new ConflictoNegocioException(
                    "CONSTANCIA_DEVOLUCION_REUTILIZADA",
                    "La referencia de operación ya fue utilizada en otra devolución."
            );
        }

        String rutaComprobante = storageService.guardar(comprobante);

        devolucion.setMetodoDevolucion(datos.metodoDevolucion());
        devolucion.setCuentaOrigen(datos.cuentaOrigen());
        devolucion.setReferenciaOperacion(referencia);
        devolucion.setDestinoDevolucion(destino);
        devolucion.setRutaComprobante(rutaComprobante);
        devolucion.setProcesadoPor(adminId);
        devolucion.setFechaDevolucion(
                ahora.truncatedTo(ChronoUnit.SECONDS)
        );
        devolucion.setEstado(EstadoDevolucion.COMPLETADA);

        return mapearAdmin(devolucionRepository.save(devolucion));
    }

    @Override
    @Transactional(readOnly = true)
    public DevolucionResumenResponse obtenerResumenParaCliente(
            Long reservaId
    ) {
        return devolucionRepository.findByPagoReservaId(reservaId)
                .filter(d -> d.getEstado() == EstadoDevolucion.COMPLETADA)
                .map(this::mapearResumen)
                .orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public DevolucionAdminResponse obtenerDetalleAdmin(Long reservaId) {
        return devolucionRepository.findByPagoReservaId(reservaId)
                .map(this::mapearAdmin)
                .orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, EstadoDevolucion> obtenerEstadosPorReservaIds(
            Collection<Long> reservaIds
    ) {
        if (reservaIds == null || reservaIds.isEmpty()) {
            return Map.of();
        }

        Map<Long, EstadoDevolucion> estados = new HashMap<>();

        for (PagoDevolucion devolucion :
                devolucionRepository.findByReservaIds(reservaIds)) {

            estados.put(
                    devolucion.getPago().getReserva().getId(),
                    devolucion.getEstado()
            );
        }

        return estados;
    }

    @Override
    @Transactional(readOnly = true)
    public ComprobanteArchivoResponse obtenerComprobante(Long reservaId) {
        PagoDevolucion devolucion =
                devolucionRepository.findByPagoReservaId(reservaId)
                        .filter(d -> d.getEstado()
                                == EstadoDevolucion.COMPLETADA)
                        .orElseThrow(() -> new RecursoNoEncontradoException(
                                "No existe un comprobante de devolución disponible."
                        ));

        return storageService.cargar(devolucion.getRutaComprobante());
    }

    private DevolucionResumenResponse mapearResumen(PagoDevolucion d) {
        return new DevolucionResumenResponse(
                d.getId(),
                d.getEstado(),
                d.getMontoDevuelto(),
                d.getMetodoDevolucion(),
                d.getDestinoDevolucion(),
                d.getFechaDevolucion(),
                tieneComprobante(d)
        );
    }

    private DevolucionAdminResponse mapearAdmin(PagoDevolucion d) {
        return new DevolucionAdminResponse(
                d.getId(),
                d.getPago().getReserva().getId(),
                d.getPago().getId(),
                d.getEstado(),
                d.getMontoDevuelto(),
                d.getFechaSolicitud(),
                d.getMetodoDevolucion(),
                d.getCuentaOrigen(),
                d.getReferenciaOperacion(),
                d.getDestinoDevolucion(),
                d.getProcesadoPor(),
                d.getFechaDevolucion(),
                tieneComprobante(d)
        );
    }

    private boolean tieneComprobante(PagoDevolucion d) {
        return d.getRutaComprobante() != null
                && !d.getRutaComprobante().isBlank();
    }

    private String normalizarOpcional(String valor, int maximo) {
        if (valor == null) {
            return null;
        }

        if (valor.length() > maximo) {
            throw new SolicitudInvalidaException(
                    "El texto supera la longitud máxima permitida."
            );
        }

        return valor.isBlank() ? null : valor.trim();
    }
}