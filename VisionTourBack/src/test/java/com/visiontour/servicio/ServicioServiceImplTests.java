package com.visiontour.servicio;

import com.visiontour.servicio.dto.ServicioEstadoRequest;
import com.visiontour.servicio.dto.ServicioRequest;
import com.visiontour.servicio.dto.ServicioResponse;
import com.visiontour.servicio.entity.Servicio;
import com.visiontour.servicio.repository.ServicioRepository;
import com.visiontour.servicio.service.ServicioServiceImpl;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias de ServicioServiceImpl (SP-02: Gestión de servicios).
 * Aíslan la lógica de negocio con Mockito sin levantar Spring ni la base de datos.
 */
@ExtendWith(MockitoExtension.class)
class ServicioServiceImplTests {

    @Mock
    private ServicioRepository servicioRepository;

    @InjectMocks
    private ServicioServiceImpl servicioService;

    @Test
    void caS0101_crearNormalizaEspaciosAsignaEstadoActivoYGuardaDescripcion() {
        ServicioRequest request = new ServicioRequest("  Alojamiento  ", "  Hotel 3 estrellas  ");

        when(servicioRepository.existsByNombreIgnoreCase("Alojamiento")).thenReturn(false);
        when(servicioRepository.save(any(Servicio.class))).thenAnswer(inv -> {
            Servicio guardado = inv.getArgument(0);
            guardado.setIdServicio(1L);
            return guardado;
        });

        ServicioResponse response = servicioService.crear(request);

        // Verificamos que la entidad guardada tenga textos recortados y estado activo automático.
        ArgumentCaptor<Servicio> captor = ArgumentCaptor.forClass(Servicio.class);
        verify(servicioRepository).save(captor.capture());
        Servicio guardado = captor.getValue();

        assertThat(guardado.getNombre()).isEqualTo("Alojamiento");
        assertThat(guardado.getDescripcion()).isEqualTo("Hotel 3 estrellas");
        assertThat(guardado.getEstado()).isTrue();
        assertThat(response.idServicio()).isEqualTo(1L);
        assertThat(response.estado()).isTrue();
    }

    @Test
    void caS0101_crearConDescripcionEnBlancoGuardaNull() {
        ServicioRequest request = new ServicioRequest("Guía turístico", "   ");

        when(servicioRepository.existsByNombreIgnoreCase("Guía turístico")).thenReturn(false);
        when(servicioRepository.save(any(Servicio.class))).thenAnswer(inv -> inv.getArgument(0));

        ServicioResponse response = servicioService.crear(request);

        assertThat(response.descripcion()).isNull();
        assertThat(response.estado()).isTrue();
    }

    @Test
    void caS0102_crearRechazaNombreVacioOSoloEspaciosSinGuardar() {
        ServicioRequest request = new ServicioRequest("   ", "Descripción válida");

        assertThatThrownBy(() -> servicioService.crear(request))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(servicioRepository, never()).save(any());
    }

    @Test
    void caS0103_crearRechazaNombreDuplicadoSinGuardar() {
        ServicioRequest request = new ServicioRequest("  transporte  ", "Buses turísticos");

        when(servicioRepository.existsByNombreIgnoreCase("transporte")).thenReturn(true);

        assertThatThrownBy(() -> servicioService.crear(request))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        verify(servicioRepository, never()).save(any());
    }

    @Test
    void caS0201_caS0301_listarRecortaFiltroNombreYDelegaAlRepositorio() {
        Servicio activo = Servicio.builder()
                .idServicio(1L).nombre("Transporte turístico").descripcion("Traslados").estado(true)
                .build();

        when(servicioRepository.buscarConFiltros("trans", true)).thenReturn(List.of(activo));

        List<ServicioResponse> resultado = servicioService.listar("  trans  ", true);

        assertThat(resultado).hasSize(1);
        assertThat(resultado.getFirst().nombre()).isEqualTo("Transporte turístico");
        verify(servicioRepository).buscarConFiltros("trans", true);
    }

    @Test
    void caS0301_listarConNombreEnBlancoEnviaNullComoFiltro() {
        when(servicioRepository.buscarConFiltros(null, null)).thenReturn(List.of());

        List<ServicioResponse> resultado = servicioService.listar("   ", null);

        assertThat(resultado).isEmpty();
        verify(servicioRepository).buscarConFiltros(null, null);
    }

    @Test
    void obtenerPorIdDevuelveServicioOLanza404SiNoExiste() {
        Servicio existente = Servicio.builder()
                .idServicio(4L).nombre("Alimentación").descripcion("Desayuno").estado(false)
                .build();

        when(servicioRepository.findById(4L)).thenReturn(Optional.of(existente));
        when(servicioRepository.findById(999L)).thenReturn(Optional.empty());

        ServicioResponse response = servicioService.obtenerPorId(4L);
        assertThat(response.idServicio()).isEqualTo(4L);
        assertThat(response.estado()).isFalse();

        assertThatThrownBy(() -> servicioService.obtenerPorId(999L))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void caS0401_actualizarConservaEstadoInactivoYLimpiaDescripcionEnBlanco() {
        Servicio existente = Servicio.builder()
                .idServicio(2L).nombre("Alimentación").descripcion("Anterior").estado(false)
                .build();

        ServicioRequest request = new ServicioRequest("  Alimentación  ", "   ");

        when(servicioRepository.findById(2L)).thenReturn(Optional.of(existente));
        when(servicioRepository.existsByNombreIgnoreCaseAndIdServicioNot("Alimentación", 2L))
                .thenReturn(false);
        when(servicioRepository.save(existente)).thenReturn(existente);

        ServicioResponse response = servicioService.actualizar(2L, request);

        // Conserva id y estado inactivo, y limpia descripción a null.
        assertThat(response.idServicio()).isEqualTo(2L);
        assertThat(response.nombre()).isEqualTo("Alimentación");
        assertThat(response.descripcion()).isNull();
        assertThat(response.estado()).isFalse();
    }

    @Test
    void caS0402_actualizarRechazaNombreDuplicadoDeOtroServicioSinModificar() {
        Servicio existente = Servicio.builder()
                .idServicio(2L).nombre("Alimentación").descripcion("Original").estado(true)
                .build();

        when(servicioRepository.findById(2L)).thenReturn(Optional.of(existente));
        when(servicioRepository.existsByNombreIgnoreCaseAndIdServicioNot("Alojamiento", 2L))
                .thenReturn(true);

        assertThatThrownBy(() -> servicioService.actualizar(2L, new ServicioRequest("Alojamiento", "Otra")))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        assertThat(existente.getNombre()).isEqualTo("Alimentación");
        verify(servicioRepository, never()).save(any());
    }

    @Test
    void caS0404_actualizarLanza404SiServicioNoExiste() {
        when(servicioRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicioService.actualizar(404L, new ServicioRequest("Nuevo", null)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);

        verify(servicioRepository, never()).save(any());
    }

    @Test
    void caS0501_caS0502_caS0503_cambiarEstadoEsExplicitoEIdempotente() {
        Servicio servicio = Servicio.builder()
                .idServicio(5L).nombre("Entradas turísticas").descripcion("Tickets").estado(true)
                .build();

        when(servicioRepository.findById(5L)).thenReturn(Optional.of(servicio));
        when(servicioRepository.save(servicio)).thenReturn(servicio);

        // Desactivar (true -> false).
        ServicioResponse desactivado = servicioService.cambiarEstado(5L, new ServicioEstadoRequest(false));
        assertThat(desactivado.estado()).isFalse();
        assertThat(desactivado.nombre()).isEqualTo("Entradas turísticas");

        // Repetir desactivación (false -> false): conserva el estado sin invertirlo.
        ServicioResponse repetido = servicioService.cambiarEstado(5L, new ServicioEstadoRequest(false));
        assertThat(repetido.estado()).isFalse();

        // Reactivar (false -> true).
        ServicioResponse reactivado = servicioService.cambiarEstado(5L, new ServicioEstadoRequest(true));
        assertThat(reactivado.estado()).isTrue();
    }

    @Test
    void caS0505_cambiarEstadoLanza404SiServicioNoExiste() {
        when(servicioRepository.findById(777L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicioService.cambiarEstado(777L, new ServicioEstadoRequest(false)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);

        verify(servicioRepository, never()).save(any());
    }
}
