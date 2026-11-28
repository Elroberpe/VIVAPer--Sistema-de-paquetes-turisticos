package com.visiontour.reserva.scheduler;

import com.visiontour.reserva.repository.ReservaRepository;
import com.visiontour.reserva.service.ReservaService;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Proceso programado que detecta reservas candidatas por lote y delega el procesamiento transaccional por reserva.
 */
@Component
@ConditionalOnProperty(name = "app.reservas.scheduler.enabled", havingValue = "true", matchIfMissing = true)
public class ReservaVencimientoScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReservaVencimientoScheduler.class);
    private static final int TAMANO_LOTE = 100;

    private final ReservaRepository reservaRepository;
    private final ReservaService reservaService;
    private final Clock clock;

    public ReservaVencimientoScheduler(
            ReservaRepository reservaRepository,
            ReservaService reservaService,
            Clock clock) {
        this.reservaRepository = reservaRepository;
        this.reservaService = reservaService;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${app.reservas.scheduler.fixed-delay-ms:60000}")
    public void procesarLimitesPendientes() {
        LocalDateTime ahora = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
        List<Long> candidatas = reservaRepository.findIdsCandidatasProcesamiento(
                ahora, ahora.toLocalDate(), PageRequest.of(0, TAMANO_LOTE));

        // Cada reserva se procesa en su propia transacción READ_COMMITTED sin bloquear la tabla completa.
        for (Long reservaId : candidatas) {
            try {
                reservaService.procesarLimites(reservaId);
            } catch (RuntimeException ex) {
                log.warn("Error al procesar límites de la reserva {}: {}", reservaId, ex.getMessage());
            }
        }
    }
}
