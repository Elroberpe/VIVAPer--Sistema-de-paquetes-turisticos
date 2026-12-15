package com.visiontour.dashboard.service;

import com.visiontour.dashboard.dto.RankingDestinoResponse;
import com.visiontour.dashboard.repository.DashboardDestinosRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardDestinosServiceTests {

    @Mock
    private DashboardDestinosRepository repository;

    private final Clock clock = Clock.fixed(
            Instant.parse("2027-01-01T02:00:00Z"), ZoneId.of("America/Lima"));

    @Test
    void debeSolicitarCincoDestinosYConservarElOrdenDelRanking() {

        RankingDestinoResponse cusco = new RankingDestinoResponse(2L, "Cusco", 12L);
        RankingDestinoResponse lima = new RankingDestinoResponse(1L, "Lima", 8L);

        DashboardDestinosService service = new DashboardDestinosService(repository, clock);
        LocalDateTime desde = LocalDateTime.of(2026, 12, 1, 0, 0);
        LocalDateTime hasta = LocalDateTime.of(2027, 1, 1, 0, 0);

        when(repository.obtenerDestinosMasSolicitados(desde, hasta, 5))
                .thenReturn(List.of(cusco, lima));

        var resultado = service.obtenerDestinosMasSolicitados(2026, 12);

        verify(repository).obtenerDestinosMasSolicitados(desde, hasta, 5);
        assertThat(resultado.resultados()).containsExactly(cusco, lima);
        assertThat(resultado.consultadoEn().toString()).isEqualTo("2026-12-31T21:00-05:00");
    }
}
