package com.visiontour.reserva.service;

import com.visiontour.common.exception.RecursoNoEncontradoException;
import com.visiontour.paquete.entity.SalidaProgramada;
import com.visiontour.paquete.enums.EstadoPaquete;
import com.visiontour.paquete.enums.EstadoSalida;
import com.visiontour.paquete.repository.SalidaProgramadaRepository;
import com.visiontour.reserva.dto.DisponibilidadSalidaResponse;
import com.visiontour.reserva.repository.ReservaRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Servicio compartido de disponibilidad y ocupación de cupos por salida programada.
 * Centraliza la regla única consumida tanto por el catálogo de Paquetes como por Reservas.
 */
@Service
@Transactional(readOnly = true)
public class DisponibilidadSalidaService {

    private static final Logger log = LoggerFactory.getLogger(DisponibilidadSalidaService.class);

    private final ReservaRepository reservaRepository;
    private final SalidaProgramadaRepository salidaProgramadaRepository;

    public DisponibilidadSalidaService(
            ReservaRepository reservaRepository,
            SalidaProgramadaRepository salidaProgramadaRepository) {
        this.reservaRepository = reservaRepository;
        this.salidaProgramadaRepository = salidaProgramadaRepository;
    }

    // Calcula el total de personas que actualmente ocupan cupo en la salida indicada.
    public long calcularCuposOcupados(Long salidaId, LocalDateTime ahora) {
        Objects.requireNonNull(ahora, "La fecha y hora actual es obligatoria.");
        SalidaProgramada salida = buscarSalida(salidaId);
        return sumarCuposOcupados(salidaId, salida.getFechaSalida(), ahora);
    }

    // Calcula la disponibilidad comercial y operativa de la salida reutilizando la misma consulta de ocupación.
    public DisponibilidadSalidaResponse consultar(Long salidaId, LocalDateTime ahora) {
        Objects.requireNonNull(ahora, "La fecha y hora actual es obligatoria.");
        SalidaProgramada salida = buscarSalida(salidaId);

        int cuposTotales = salida.getCuposTotales();
        long cuposOcupados = sumarCuposOcupados(salidaId, salida.getFechaSalida(), ahora);

        // Si datos incoherentes arrojan más ocupación que capacidad, se registra incidencia y no se ofrecen cupos.
        boolean ocupacionExcedeCapacidad = cuposOcupados > cuposTotales;
        if (ocupacionExcedeCapacidad) {
            log.warn("Inconsistencia de cupos en salida {}: cuposOcupados={} supera cuposTotales={}.",
                    salidaId, cuposOcupados, cuposTotales);
        }

        int cuposDisponibles = ocupacionExcedeCapacidad
                ? 0
                : (int) Math.max(0L, (long) cuposTotales - cuposOcupados);

        boolean paquetePublicado = salida.getPaquete().getEstado() == EstadoPaquete.PUBLICADO;
        boolean salidaDisponible = salida.getEstado() == EstadoSalida.DISPONIBLE;
        // Solo se permite reservar hasta dos días calendario antes de la salida, inclusive.
        boolean dentroDePlazo = !ahora.toLocalDate().isAfter(salida.getFechaSalida().minusDays(2));

        boolean permiteReservar = !ocupacionExcedeCapacidad
                && paquetePublicado
                && salidaDisponible
                && dentroDePlazo
                && cuposDisponibles > 0;

        return new DisponibilidadSalidaResponse(cuposTotales, cuposDisponibles, permiteReservar);
    }

    private SalidaProgramada buscarSalida(Long salidaId) {
        if (salidaId == null) {
            throw new RecursoNoEncontradoException("La salida programada no existe.");
        }
        return salidaProgramadaRepository.findById(salidaId)
                .orElseThrow(() -> new RecursoNoEncontradoException("La salida programada no existe."));
    }

    private long sumarCuposOcupados(Long salidaId, LocalDate fechaSalida, LocalDateTime ahora) {
        // El límite operativo de salida inicia a las 00:00 del día de la salida en Lima.
        LocalDateTime limiteSalida = fechaSalida.atStartOfDay();
        return reservaRepository.sumarCuposOcupados(salidaId, limiteSalida, ahora);
    }
}
