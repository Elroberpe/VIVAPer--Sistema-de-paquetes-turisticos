package com.visiontour.reserva;

import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.visiontour.reserva.repository.ReservaRepository;
import com.visiontour.reserva.scheduler.ReservaVencimientoScheduler;
import com.visiontour.reserva.service.ReservaService;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
class ReservaVencimientoSchedulerTests {

    private static final ZoneId ZONA_LIMA = ZoneId.of("America/Lima");

    @Mock
    private ReservaRepository reservaRepository;
    @Mock
    private ReservaService reservaService;

    @Test
    void procesarLimitesPendientesContinuaLoteAunqueFalleUnaReserva() {
        LocalDateTime ahora = LocalDateTime.of(2026, 12, 27, 14, 0, 0);
        Clock clock = Clock.fixed(ahora.atZone(ZONA_LIMA).toInstant(), ZONA_LIMA);
        ReservaVencimientoScheduler scheduler =
                new ReservaVencimientoScheduler(reservaRepository, reservaService, clock);

        when(reservaRepository.findIdsCandidatasProcesamiento(
                ahora, LocalDate.of(2026, 12, 27), PageRequest.of(0, 100)))
                .thenReturn(List.of(10L, 11L, 12L));
        doNothing().when(reservaService).procesarLimites(10L);
        doThrow(new RuntimeException("Error transitorio")).when(reservaService).procesarLimites(11L);
        doNothing().when(reservaService).procesarLimites(12L);

        scheduler.procesarLimitesPendientes();

        verify(reservaService).procesarLimites(10L);
        verify(reservaService).procesarLimites(11L);
        verify(reservaService).procesarLimites(12L);
    }
}
