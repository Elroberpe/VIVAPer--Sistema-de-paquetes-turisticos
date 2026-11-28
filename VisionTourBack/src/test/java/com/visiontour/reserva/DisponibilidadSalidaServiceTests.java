package com.visiontour.reserva;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.visiontour.common.exception.RecursoNoEncontradoException;
import com.visiontour.paquete.entity.PaqueteTuristico;
import com.visiontour.paquete.entity.SalidaProgramada;
import com.visiontour.paquete.enums.EstadoPaquete;
import com.visiontour.paquete.enums.EstadoSalida;
import com.visiontour.paquete.repository.SalidaProgramadaRepository;
import com.visiontour.reserva.dto.DisponibilidadSalidaResponse;
import com.visiontour.reserva.repository.ReservaRepository;
import com.visiontour.reserva.service.DisponibilidadSalidaService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DisponibilidadSalidaServiceTests {

    @Mock
    private ReservaRepository reservaRepository;

    @Mock
    private SalidaProgramadaRepository salidaProgramadaRepository;

    @InjectMocks
    private DisponibilidadSalidaService service;

    private SalidaProgramada crearSalida(Long id, LocalDate fechaSalida, int cuposTotales,
                                         EstadoPaquete estadoPaquete, EstadoSalida estadoSalida) {
        PaqueteTuristico paquete = new PaqueteTuristico();
        paquete.setId(1L);
        paquete.setEstado(estadoPaquete);

        SalidaProgramada salida = new SalidaProgramada();
        salida.setId(id);
        salida.setPaquete(paquete);
        salida.setFechaSalida(fechaSalida);
        salida.setCuposTotales(cuposTotales);
        salida.setEstado(estadoSalida);
        return salida;
    }

    @Test
    void calcularCuposOcupadosUsaInicioDelDiaDeSalidaComoLimite() {
        LocalDate fechaSalida = LocalDate.of(2026, 12, 12);
        LocalDateTime ahora = LocalDateTime.of(2026, 12, 10, 15, 30, 0);
        SalidaProgramada salida = crearSalida(10L, fechaSalida, 15, EstadoPaquete.PUBLICADO, EstadoSalida.DISPONIBLE);

        when(salidaProgramadaRepository.findById(10L)).thenReturn(Optional.of(salida));
        when(reservaRepository.sumarCuposOcupados(10L, fechaSalida.atStartOfDay(), ahora)).thenReturn(9L);

        long ocupados = service.calcularCuposOcupados(10L, ahora);

        assertThat(ocupados).isEqualTo(9L);
        verify(reservaRepository).sumarCuposOcupados(10L, LocalDateTime.of(2026, 12, 12, 0, 0), ahora);
    }

    @Test
    void consultarDevuelveDisponibilidadYPermiteReservarHastaDosDiasAntesInclusive() {
        LocalDate fechaSalida = LocalDate.of(2026, 12, 12);
        LocalDateTime ultimoDiaPermitido = LocalDateTime.of(2026, 12, 10, 23, 59, 59);
        SalidaProgramada salida = crearSalida(10L, fechaSalida, 15, EstadoPaquete.PUBLICADO, EstadoSalida.DISPONIBLE);

        when(salidaProgramadaRepository.findById(10L)).thenReturn(Optional.of(salida));
        when(reservaRepository.sumarCuposOcupados(10L, fechaSalida.atStartOfDay(), ultimoDiaPermitido)).thenReturn(9L);

        DisponibilidadSalidaResponse response = service.consultar(10L, ultimoDiaPermitido);

        assertThat(response.cuposTotales()).isEqualTo(15);
        assertThat(response.cuposDisponibles()).isEqualTo(6);
        assertThat(response.permiteReservar()).isTrue();
    }

    @Test
    void consultarBloqueaReservaDesdeUnDiaAntesAunqueHayaCupos() {
        LocalDate fechaSalida = LocalDate.of(2026, 12, 12);
        LocalDateTime diaPosteriorAlCierre = LocalDateTime.of(2026, 12, 11, 0, 0, 0);
        SalidaProgramada salida = crearSalida(10L, fechaSalida, 15, EstadoPaquete.PUBLICADO, EstadoSalida.DISPONIBLE);

        when(salidaProgramadaRepository.findById(10L)).thenReturn(Optional.of(salida));
        when(reservaRepository.sumarCuposOcupados(10L, fechaSalida.atStartOfDay(), diaPosteriorAlCierre)).thenReturn(5L);

        DisponibilidadSalidaResponse response = service.consultar(10L, diaPosteriorAlCierre);

        assertThat(response.cuposDisponibles()).isEqualTo(10);
        assertThat(response.permiteReservar()).isFalse();
    }

    @Test
    void consultarNoPermiteReservarCuandoPaqueteInactivoOSalidaCancelada() {
        LocalDate fechaSalida = LocalDate.of(2026, 12, 12);
        LocalDateTime ahora = LocalDateTime.of(2026, 12, 8, 10, 0, 0);

        SalidaProgramada paqueteInactivo = crearSalida(10L, fechaSalida, 15, EstadoPaquete.INACTIVO, EstadoSalida.DISPONIBLE);
        when(salidaProgramadaRepository.findById(10L)).thenReturn(Optional.of(paqueteInactivo));
        when(reservaRepository.sumarCuposOcupados(10L, fechaSalida.atStartOfDay(), ahora)).thenReturn(0L);
        assertThat(service.consultar(10L, ahora).permiteReservar()).isFalse();

        SalidaProgramada salidaCancelada = crearSalida(11L, fechaSalida, 15, EstadoPaquete.PUBLICADO, EstadoSalida.CANCELADA);
        when(salidaProgramadaRepository.findById(11L)).thenReturn(Optional.of(salidaCancelada));
        when(reservaRepository.sumarCuposOcupados(11L, fechaSalida.atStartOfDay(), ahora)).thenReturn(0L);
        assertThat(service.consultar(11L, ahora).permiteReservar()).isFalse();
    }

    @Test
    void consultarDefiendeAnteInconsistenciaConOcupadosMayoresACapacidad() {
        LocalDate fechaSalida = LocalDate.of(2026, 12, 12);
        LocalDateTime ahora = LocalDateTime.of(2026, 12, 8, 10, 0, 0);
        SalidaProgramada salida = crearSalida(10L, fechaSalida, 10, EstadoPaquete.PUBLICADO, EstadoSalida.DISPONIBLE);

        when(salidaProgramadaRepository.findById(10L)).thenReturn(Optional.of(salida));
        when(reservaRepository.sumarCuposOcupados(10L, fechaSalida.atStartOfDay(), ahora)).thenReturn(13L);

        DisponibilidadSalidaResponse response = service.consultar(10L, ahora);

        assertThat(response.cuposTotales()).isEqualTo(10);
        assertThat(response.cuposDisponibles()).isZero();
        assertThat(response.permiteReservar()).isFalse();
    }

    @Test
    void lanzar404SiSalidaNoExiste() {
        LocalDateTime ahora = LocalDateTime.of(2026, 12, 8, 10, 0, 0);
        when(salidaProgramadaRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.consultar(999L, ahora))
                .isInstanceOf(RecursoNoEncontradoException.class);
        assertThatThrownBy(() -> service.calcularCuposOcupados(999L, ahora))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }
}
