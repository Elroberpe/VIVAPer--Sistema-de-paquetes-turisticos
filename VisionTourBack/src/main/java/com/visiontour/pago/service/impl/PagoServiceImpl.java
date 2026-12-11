package com.visiontour.pago.service.impl;

import com.visiontour.common.exception.AccesoDenegadoNegocioException;
import com.visiontour.common.exception.ConflictoNegocioException;
import com.visiontour.common.exception.RecursoNoEncontradoException;
import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.pago.dto.ComprobanteArchivoResponse;
import com.visiontour.pago.dto.ComprobanteHistorialResponse;
import com.visiontour.pago.dto.MovimientoRegistradoResponse;
import com.visiontour.pago.dto.MovimientoVerificadoRequest;
import com.visiontour.pago.dto.PagoHistorialResponse;
import com.visiontour.pago.dto.PagoResumenResponse;
import com.visiontour.pago.dto.ResolverPagoRequest;
import com.visiontour.pago.entity.Pago;
import com.visiontour.pago.entity.PagoComprobante;
import com.visiontour.pago.enums.DecisionResolucion;
import com.visiontour.pago.enums.EstadoComprobante;
import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.pago.enums.MetodoPago;
import com.visiontour.pago.repository.PagoComprobanteRepository;
import com.visiontour.pago.repository.PagoRepository;
import com.visiontour.pago.service.ComprobanteStorageService;
import com.visiontour.pago.service.PagoService;
import com.visiontour.reserva.entity.Reserva;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Implementación de las reglas financieras, versiones de comprobantes y consultas del módulo Pagos.
 */
@Service
@RequiredArgsConstructor
public class PagoServiceImpl implements PagoService {

    private static final String MOTIVO_PUBLICO_SIN_ABONO =
            "No se verificó ningún abono correspondiente a la reserva";
    private static final String MOTIVO_PUBLICO_CANCELADA_CON_DEVOLUCION =
            "Reserva cancelada con devolución en trámite";

    private final PagoRepository pagoRepository;
    private final PagoComprobanteRepository comprobanteRepository;
    private final ComprobanteStorageService storageService;
    // Se usa EntityManager.getReference para enlazar la FK de Reserva sin acoplar ReservaService ni ReservaRepository.
    private final EntityManager entityManager;

    @Override
    @Transactional
    public void registrarPagoInicial(Long reservaId, MetodoPago metodo, MultipartFile archivo, LocalDateTime ahora) {
        if (reservaId == null || metodo == null || ahora == null) {
            throw new SolicitudInvalidaException("Los datos iniciales del pago son obligatorios.");
        }
        if (pagoRepository.findByReservaId(reservaId).isPresent()) {
            throw new ConflictoNegocioException("La reserva ya cuenta con un pago registrado.");
        }

        String rutaArchivo = storageService.guardar(archivo);
        LocalDateTime fechaEnvio = truncarASegundos(ahora);

        Pago pago = new Pago();
        pago.setReserva(entityManager.getReference(Reserva.class, reservaId));
        pago.setEstado(EstadoPago.EN_REVISION);
        Pago pagoGuardado = pagoRepository.save(pago);

        PagoComprobante comprobante = new PagoComprobante();
        comprobante.setPago(pagoGuardado);
        comprobante.setNumeroVersion(1);
        comprobante.setMetodoPago(metodo);
        comprobante.setRutaArchivo(rutaArchivo);
        comprobante.setEstado(EstadoComprobante.EN_REVISION);
        comprobante.setFechaEnvio(fechaEnvio);
        comprobanteRepository.save(comprobante);
    }

    @Override
    @Transactional
    public Pago bloquearPago(Long reservaId) {
        if (reservaId == null) {
            throw new SolicitudInvalidaException("El identificador de la reserva es obligatorio.");
        }
        Pago pago = pagoRepository.findByReservaIdForUpdate(reservaId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe un pago asociado a la reserva."));
        // Adquirimos también el bloqueo del comprobante actual respetando el orden Pago -> PagoComprobante.
        obtenerComprobanteActualForUpdate(pago.getId());
        return pago;
    }

    @Override
    @Transactional
    public void aprobarPago(Pago p, int numeroVersion, BigDecimal precioTotal,
                            MovimientoVerificadoRequest movimiento, Long adminId, LocalDateTime ahora) {
        validarArgumentosComunes(p, adminId, ahora);
        if (precioTotal == null || movimiento == null) {
            throw new SolicitudInvalidaException("El precio total y los datos del movimiento son obligatorios.");
        }
        if (p.getEstado() != EstadoPago.EN_REVISION) {
            throw new ConflictoNegocioException("Solo puede aprobarse un pago que se encuentre en revisión.");
        }

        PagoComprobante actual = obtenerComprobanteActualForUpdate(p.getId());
        validarVersionCoincidente(actual, numeroVersion);
        if (actual.getEstado() != EstadoComprobante.EN_REVISION) {
            throw new ConflictoNegocioException("El comprobante actual no se encuentra en revisión.");
        }

        String referenciaNormalizada = validarYAplicarMovimiento(p, precioTotal, movimiento);
        LocalDateTime fechaRevision = truncarASegundos(ahora);

        p.setCuentaReceptora(movimiento.cuentaReceptora());
        p.setReferenciaOperacion(referenciaNormalizada);
        p.setEstado(EstadoPago.APROBADO);

        actual.setEstado(EstadoComprobante.APROBADO);
        actual.setRevisadoPor(adminId);
        actual.setFechaRevision(fechaRevision);
        actual.setMotivoRechazo(null);

        pagoRepository.save(p);
        comprobanteRepository.save(actual);
    }

    @Override
    @Transactional
    public void observarPago(Pago p, int numeroVersion, String motivo, Long adminId, LocalDateTime ahora) {
        validarArgumentosComunes(p, adminId, ahora);
        String motivoLimpio = validarMotivoObligatorio(motivo);

        if (p.getEstado() != EstadoPago.EN_REVISION) {
            throw new ConflictoNegocioException("Solo puede observarse un pago que se encuentre en revisión.");
        }

        PagoComprobante actual = obtenerComprobanteActualForUpdate(p.getId());
        validarVersionCoincidente(actual, numeroVersion);
        if (actual.getEstado() != EstadoComprobante.EN_REVISION) {
            throw new ConflictoNegocioException("El comprobante actual no se encuentra en revisión.");
        }

        LocalDateTime fechaRevision = truncarASegundos(ahora);

        p.setEstado(EstadoPago.RECHAZADO);
        actual.setEstado(EstadoComprobante.RECHAZADO);
        actual.setRevisadoPor(adminId);
        actual.setFechaRevision(fechaRevision);
        actual.setMotivoRechazo(motivoLimpio);

        pagoRepository.save(p);
        comprobanteRepository.save(actual);
    }

    @Override
    @Transactional
    public void reemplazarComprobante(Pago p, MetodoPago metodo, MultipartFile archivo, LocalDateTime ahora) {
        if (p == null || metodo == null || ahora == null) {
            throw new SolicitudInvalidaException("Los datos para reenviar el comprobante son obligatorios.");
        }
        if (p.getEstado() != EstadoPago.RECHAZADO) {
            throw new ConflictoNegocioException("Solo se permite reenviar un comprobante cuando el pago fue observado.");
        }

        PagoComprobante actual = obtenerComprobanteActualForUpdate(p.getId());
        if (actual.getNumeroVersion() != 1) {
            throw new ConflictoNegocioException("Ya se utilizó el único reenvío de comprobante permitido.");
        }
        if (actual.getEstado() != EstadoComprobante.RECHAZADO) {
            throw new ConflictoNegocioException("El comprobante actual debe estar rechazado para poder reenviarlo.");
        }

        // Guardamos la nueva imagen sin alterar ni eliminar la versión 1 existente.
        String nuevaRuta = storageService.guardar(archivo);
        LocalDateTime fechaEnvio = truncarASegundos(ahora);

        PagoComprobante version2 = new PagoComprobante();
        version2.setPago(p);
        version2.setNumeroVersion(2);
        version2.setMetodoPago(metodo);
        version2.setRutaArchivo(nuevaRuta);
        version2.setEstado(EstadoComprobante.EN_REVISION);
        version2.setFechaEnvio(fechaEnvio);

        p.setEstado(EstadoPago.EN_REVISION);

        comprobanteRepository.save(version2);
        pagoRepository.save(p);
    }

    @Override
    @Transactional
    public void resolverPago(Pago p, ResolverPagoRequest datos, BigDecimal precioTotal,
                             Long adminId, LocalDateTime ahora) {
        validarArgumentosComunes(p, adminId, ahora);
        if (datos == null || datos.decision() == null || datos.numeroVersion() == null) {
            throw new SolicitudInvalidaException("Los datos de resolución son obligatorios.");
        }
        validarMotivoObligatorio(datos.motivo());

        if (p.getEstado() == EstadoPago.APROBADO || p.getEstado() == EstadoPago.DEVUELTO) {
            throw new ConflictoNegocioException("No es posible resolver un pago que ya fue aprobado o devuelto.");
        }

        PagoComprobante actual = obtenerComprobanteActualForUpdate(p.getId());
        validarVersionCoincidente(actual, datos.numeroVersion());

        EstadoComprobante estadoAnterior = actual.getEstado();
        LocalDateTime fechaResolucion = truncarASegundos(ahora);

        if (datos.decision() == DecisionResolucion.CONFIRMAR) {
            if (precioTotal == null || datos.movimiento() == null) {
                throw new SolicitudInvalidaException(
                        "Los datos del movimiento verificado son obligatorios al confirmar una resolución.");
            }
            String referenciaNormalizada = validarYAplicarMovimiento(p, precioTotal, datos.movimiento());
            p.setCuentaReceptora(datos.movimiento().cuentaReceptora());
            p.setReferenciaOperacion(referenciaNormalizada);
            p.setEstado(EstadoPago.APROBADO);

            actual.setEstado(EstadoComprobante.APROBADO);
            // Solo registramos primera revisión si estaba EN_REVISION; si ya fue RECHAZADO la conservamos intacta.
            if (estadoAnterior == EstadoComprobante.EN_REVISION) {
                actual.setRevisadoPor(adminId);
                actual.setFechaRevision(fechaResolucion);
                actual.setMotivoRechazo(null);
            }
        } else if (datos.decision() == DecisionResolucion.CANCELAR_SIN_ABONO) {
            if (datos.movimiento() != null) {
                throw new SolicitudInvalidaException(
                        "No se debe enviar un movimiento bancario al cancelar sin abono.");
            }
            p.setEstado(EstadoPago.RECHAZADO);
            actual.setEstado(EstadoComprobante.RECHAZADO);
            if (estadoAnterior == EstadoComprobante.EN_REVISION) {
                actual.setRevisadoPor(adminId);
                actual.setFechaRevision(fechaResolucion);
                actual.setMotivoRechazo(MOTIVO_PUBLICO_SIN_ABONO);
            }
        }

        pagoRepository.save(p);
        comprobanteRepository.save(actual);
    }

    @Override
    @Transactional
    public void rechazarPagoPorCancelacionConDevolucion(Pago p, Long adminId, LocalDateTime ahora) {
        validarArgumentosComunes(p, adminId, ahora);
        if (p.getEstado() == EstadoPago.APROBADO || p.getEstado() == EstadoPago.DEVUELTO) {
            throw new ConflictoNegocioException(
                    "Un pago aprobado o devuelto no puede marcarse como rechazado al cancelar.");
        }

        // Solo pasamos a RECHAZADO si estaba EN_REVISION; si ya era RECHAZADO conservamos su primera revisión.
        if (p.getEstado() == EstadoPago.RECHAZADO) {
            return;
        }

        PagoComprobante actual = obtenerComprobanteActualForUpdate(p.getId());
        EstadoComprobante estadoAnterior = actual.getEstado();
        LocalDateTime fechaResolucion = truncarASegundos(ahora);

        p.setEstado(EstadoPago.RECHAZADO);
        actual.setEstado(EstadoComprobante.RECHAZADO);
        if (estadoAnterior == EstadoComprobante.EN_REVISION) {
            actual.setRevisadoPor(adminId);
            actual.setFechaRevision(fechaResolucion);
            actual.setMotivoRechazo(MOTIVO_PUBLICO_CANCELADA_CON_DEVOLUCION);
        }

        pagoRepository.save(p);
        comprobanteRepository.save(actual);
    }

    @Override
    @Transactional(readOnly = true)
    public PagoResumenResponse obtenerResumen(Long reservaId) {
        if (reservaId == null) {
            throw new SolicitudInvalidaException("El identificador de la reserva es obligatorio.");
        }
        Pago pago = pagoRepository.findByReservaId(reservaId)
                .orElseThrow(() -> new IllegalStateException(
                        "Inconsistencia interna: no existe un pago registrado para la reserva " + reservaId + "."));
        PagoComprobante actual = comprobanteRepository.findTopByPagoIdOrderByNumeroVersionDesc(pago.getId())
                .orElseThrow(() -> new IllegalStateException(
                        "Inconsistencia interna: el pago " + pago.getId() + " no tiene comprobantes."));
        return aResumen(pago, actual);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, PagoResumenResponse> obtenerResumenes(Collection<Long> reservaIds) {
        if (reservaIds == null || reservaIds.isEmpty()) {
            return Map.of();
        }
        Set<Long> idsUnicos = new LinkedHashSet<>(reservaIds);
        List<PagoComprobante> comprobantes = comprobanteRepository.findPorReservaIdsOrdenadoPorVersionDesc(idsUnicos);

        Map<Long, PagoResumenResponse> resumenes = new LinkedHashMap<>();
        // Como vienen ordenados por versión descendente, el primer elemento de cada reserva es su comprobante actual.
        for (PagoComprobante comprobante : comprobantes) {
            Long reservaId = comprobante.getPago().getReserva().getId();
            resumenes.putIfAbsent(reservaId, aResumen(comprobante.getPago(), comprobante));
        }

        if (resumenes.size() < idsUnicos.size()) {
            throw new IllegalStateException(
                    "Inconsistencia interna: faltan registros de pago o comprobante para algunas reservas.");
        }
        return resumenes;
    }

    @Override
    @Transactional(readOnly = true)
    public PagoHistorialResponse obtenerHistorial(Long reservaId) {
        if (reservaId == null) {
            throw new SolicitudInvalidaException("El identificador de la reserva es obligatorio.");
        }
        Pago pago = pagoRepository.findByReservaId(reservaId)
                .orElseThrow(() -> new IllegalStateException(
                        "Inconsistencia interna: no existe un pago registrado para la reserva " + reservaId + "."));
        List<PagoComprobante> comprobantes = comprobanteRepository.findByPagoIdOrderByNumeroVersionAsc(pago.getId());
        if (comprobantes.isEmpty()) {
            throw new IllegalStateException(
                    "Inconsistencia interna: el pago " + pago.getId() + " no tiene versiones de comprobante.");
        }

        List<ComprobanteHistorialResponse> versiones = comprobantes.stream()
                .map(c -> new ComprobanteHistorialResponse(
                        c.getNumeroVersion(),
                        c.getMetodoPago(),
                        c.getEstado(),
                        c.getFechaEnvio(),
                        c.getRevisadoPor(),
                        c.getFechaRevision(),
                        c.getMotivoRechazo()))
                .toList();

        MovimientoRegistradoResponse movimiento = pago.getEstado() == EstadoPago.APROBADO
                ? new MovimientoRegistradoResponse(pago.getCuentaReceptora(), pago.getReferenciaOperacion())
                : null;

        return new PagoHistorialResponse(versiones, movimiento);
    }

    @Override
    @Transactional(readOnly = true)
    public ComprobanteArchivoResponse obtenerComprobante(Long reservaId, Integer numeroVersion, boolean esAdmin) {
        if (reservaId == null) {
            throw new SolicitudInvalidaException("El identificador de la reserva es obligatorio.");
        }
        if (numeroVersion != null && numeroVersion != 1 && numeroVersion != 2) {
            throw new SolicitudInvalidaException("El número de versión solicitado debe ser 1 o 2.");
        }

        Pago pago = pagoRepository.findByReservaId(reservaId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe un pago asociado a la reserva."));
        PagoComprobante actual = comprobanteRepository.findTopByPagoIdOrderByNumeroVersionDesc(pago.getId())
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe comprobante registrado para el pago."));

        PagoComprobante objetivo;
        if (numeroVersion == null) {
            objetivo = actual;
        } else if (!esAdmin && numeroVersion != actual.getNumeroVersion()) {
            throw new AccesoDenegadoNegocioException(
                    "No tienes permiso para consultar una versión distinta a la actual del comprobante.");
        } else if (numeroVersion == actual.getNumeroVersion()) {
            objetivo = actual;
        } else {
            objetivo = comprobanteRepository.findByPagoIdAndNumeroVersion(pago.getId(), numeroVersion)
                    .orElseThrow(() -> new RecursoNoEncontradoException(
                            "La versión " + numeroVersion + " del comprobante no existe."));
        }

        return storageService.cargar(objetivo.getRutaArchivo());
    }

    private PagoComprobante obtenerComprobanteActualForUpdate(Long pagoId) {
        return comprobanteRepository.findByPagoIdOrderByNumeroVersionDescForUpdate(pagoId)
                .stream()
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Inconsistencia interna: el pago " + pagoId + " no tiene comprobantes asociados."));
    }

    private void validarVersionCoincidente(PagoComprobante actual, int numeroVersionEsperado) {
        if (actual.getNumeroVersion() != numeroVersionEsperado) {
            throw new ConflictoNegocioException(
                    "VERSION_COMPROBANTE_INCOMPATIBLE",
                    "La versión del comprobante cambió. Vuelve a consultar la reserva antes de decidir.");
        }
    }

    private String validarYAplicarMovimiento(Pago pago, BigDecimal precioTotal, MovimientoVerificadoRequest movimiento) {
        if (movimiento.cuentaReceptora() == null || movimiento.importeVerificado() == null) {
            throw new SolicitudInvalidaException("La cuenta receptora y el importe verificado son obligatorios.");
        }
        if (movimiento.importeVerificado().compareTo(precioTotal) != 0) {
            throw new ConflictoNegocioException(
                    "El importe verificado no coincide con el precio total de la reserva.");
        }

        String referenciaNormalizada = normalizarReferencia(movimiento.referenciaOperacion());
        boolean abonoDuplicado = pago.getId() == null
                ? pagoRepository.existsByCuentaReceptoraAndReferenciaOperacion(
                        movimiento.cuentaReceptora(), referenciaNormalizada)
                : pagoRepository.existsByCuentaReceptoraAndReferenciaOperacionAndIdNot(
                        movimiento.cuentaReceptora(), referenciaNormalizada, pago.getId());
        if (abonoDuplicado) {
            throw new ConflictoNegocioException(
                    "ABONO_REUTILIZADO",
                    "El movimiento bancario ya fue utilizado en otra reserva aprobada.");
        }
        return referenciaNormalizada;
    }

    // Recorta extremos y colapsa espacios internos manteniendo intactos los ceros iniciales.
    private String normalizarReferencia(String referencia) {
        if (referencia == null) {
            throw new SolicitudInvalidaException("La referencia de operación es obligatoria.");
        }
        String normalizada = referencia.trim().replaceAll("\\s+", " ");
        if (normalizada.isBlank() || normalizada.length() > 100) {
            throw new SolicitudInvalidaException(
                    "La referencia de operación es obligatoria y no puede superar 100 caracteres.");
        }
        return normalizada;
    }

    private String validarMotivoObligatorio(String motivo) {
        if (motivo == null || motivo.isBlank()) {
            throw new SolicitudInvalidaException("El motivo es obligatorio.");
        }
        String limpio = motivo.trim();
        if (limpio.length() > 500) {
            throw new SolicitudInvalidaException("El motivo no puede superar los 500 caracteres.");
        }
        return limpio;
    }

    private void validarArgumentosComunes(Pago p, Long adminId, LocalDateTime ahora) {
        if (p == null || adminId == null || ahora == null) {
            throw new SolicitudInvalidaException("Faltan parámetros obligatorios para procesar el pago.");
        }
    }

    private PagoResumenResponse aResumen(Pago pago, PagoComprobante actual) {
        String motivoObservacion = actual.getEstado() == EstadoComprobante.RECHAZADO
                ? actual.getMotivoRechazo()
                : null;
        return new PagoResumenResponse(
                pago.getId(),
                actual.getMetodoPago(),
                pago.getEstado(),
                actual.getFechaEnvio(),
                actual.getNumeroVersion(),
                motivoObservacion);
    }

    private LocalDateTime truncarASegundos(LocalDateTime fecha) {
        return fecha.truncatedTo(ChronoUnit.SECONDS);
    }
}
