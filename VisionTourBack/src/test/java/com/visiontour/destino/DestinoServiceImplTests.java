package com.visiontour.destino;

import com.visiontour.destino.dto.DestinoEstadoRequest;
import com.visiontour.destino.dto.DestinoRequest;
import com.visiontour.destino.dto.DestinoResponse;
import com.visiontour.destino.entity.Destino;
import com.visiontour.destino.repository.DestinoRepository;
import com.visiontour.destino.service.DestinoServiceImpl;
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
 * Pruebas unitarias de DestinoServiceImpl (SP-01: Gestión de destinos).
 * Usan Mockito para aislar la lógica de negocio sin levantar Spring ni la base de datos.
 */
@ExtendWith(MockitoExtension.class)
class DestinoServiceImplTests {

    @Mock
    private DestinoRepository destinoRepository;

    @InjectMocks
    private DestinoServiceImpl destinoService;

    // Helper para construir un DestinoRequest válido de prueba.
    private DestinoRequest crearRequest(String nombre, String ubicacion, String subtitulo,
            String descripcion, String imagenUrl) {
        DestinoRequest request = new DestinoRequest();
        request.setNombre(nombre);
        request.setUbicacion(ubicacion);
        request.setSubtitulo(subtitulo);
        request.setDescripcion(descripcion);
        request.setImagenUrl(imagenUrl);
        return request;
    }

    // Helper para construir un DestinoEstadoRequest.
    private DestinoEstadoRequest crearEstadoRequest(Boolean estado) {
        DestinoEstadoRequest request = new DestinoEstadoRequest();
        request.setEstado(estado);
        return request;
    }

    @Test
    void caD0101_crearNormalizaEspaciosAsignaEstadoActivoYGuardaImagenValida() {
        DestinoRequest request = crearRequest(
                "  Cusco  ", "  Cusco, Perú  ", "  Capital histórica  ",
                "  Recorre el Valle Sagrado.  ", "  https://cdn.vivaair.pe/cusco.jpg  ");

        when(destinoRepository.existsByNombreIgnoreCaseAndUbicacionIgnoreCase("Cusco", "Cusco, Perú"))
                .thenReturn(false);
        when(destinoRepository.save(any(Destino.class))).thenAnswer(inv -> {
            Destino guardado = inv.getArgument(0);
            guardado.setIdDestino(1L);
            return guardado;
        });

        DestinoResponse response = destinoService.crear(request);

        // Verificamos que la entidad enviada a guardar tenga textos recortados y estado activo.
        ArgumentCaptor<Destino> captor = ArgumentCaptor.forClass(Destino.class);
        verify(destinoRepository).save(captor.capture());
        Destino guardado = captor.getValue();

        assertThat(guardado.getNombre()).isEqualTo("Cusco");
        assertThat(guardado.getUbicacion()).isEqualTo("Cusco, Perú");
        assertThat(guardado.getSubtitulo()).isEqualTo("Capital histórica");
        assertThat(guardado.getDescripcion()).isEqualTo("Recorre el Valle Sagrado.");
        assertThat(guardado.getImagenUrl()).isEqualTo("https://cdn.vivaair.pe/cusco.jpg");
        assertThat(guardado.getEstado()).isTrue();

        assertThat(response.getIdDestino()).isEqualTo(1L);
        assertThat(response.getEstado()).isTrue();
    }

    @Test
    void caD0101_crearConImagenEnBlancoGuardaNull() {
        DestinoRequest request = crearRequest(
                "Paracas", "Ica, Perú", "Reserva nacional", "Playas y fauna marina.", "   ");

        when(destinoRepository.existsByNombreIgnoreCaseAndUbicacionIgnoreCase("Paracas", "Ica, Perú"))
                .thenReturn(false);
        when(destinoRepository.save(any(Destino.class))).thenAnswer(inv -> inv.getArgument(0));

        DestinoResponse response = destinoService.crear(request);

        // Si imagenUrl viene con solo espacios, se normaliza a null.
        assertThat(response.getImagenUrl()).isNull();
        assertThat(response.getEstado()).isTrue();
    }

    @Test
    void caD0103_crearRechazaDuplicadoNombreYUbicacionSinGuardar() {
        DestinoRequest request = crearRequest(
                "  cusco ", " CUSCO, PERÚ ", "Subtítulo", "Descripción", null);

        when(destinoRepository.existsByNombreIgnoreCaseAndUbicacionIgnoreCase("cusco", "CUSCO, PERÚ"))
                .thenReturn(true);

        assertThatThrownBy(() -> destinoService.crear(request))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        // Confirmamos que nunca se intentó persistir el duplicado.
        verify(destinoRepository, never()).save(any());
    }

    @Test
    void caD0202_listarRecortaFiltroNombreYDelegaAlRepositorio() {
        Destino activo = Destino.builder()
                .idDestino(1L).nombre("Cusco").ubicacion("Cusco, Perú")
                .subtitulo("Andes").descripcion("Historia").imagenUrl(null).estado(true)
                .build();

        when(destinoRepository.buscarConFiltros("cus", true)).thenReturn(List.of(activo));

        List<DestinoResponse> resultado = destinoService.listar("  cus  ", true);

        assertThat(resultado).hasSize(1);
        assertThat(resultado.getFirst().getNombre()).isEqualTo("Cusco");
        verify(destinoRepository).buscarConFiltros("cus", true);
    }

    @Test
    void caD0301_obtenerPorIdDevuelveDestinoInclusoSiEstaInactivo() {
        Destino inactivo = Destino.builder()
                .idDestino(5L).nombre("Puno").ubicacion("Puno, Perú")
                .subtitulo("Lago Titicaca").descripcion("Islas flotantes")
                .imagenUrl(null).estado(false)
                .build();

        when(destinoRepository.findById(5L)).thenReturn(Optional.of(inactivo));

        DestinoResponse response = destinoService.obtenerPorId(5L);

        assertThat(response.getIdDestino()).isEqualTo(5L);
        assertThat(response.getEstado()).isFalse();
    }

    @Test
    void caD0302_obtenerPorIdLanza404SiNoExiste() {
        when(destinoRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> destinoService.obtenerPorId(999L))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void caD0401_actualizarConservaEstadoInactivoYLimpiaImagenEnBlanco() {
        Destino existente = Destino.builder()
                .idDestino(3L).nombre("Ica").ubicacion("Ica, Perú")
                .subtitulo("Oasis").descripcion("Descripción anterior")
                .imagenUrl("https://cdn.vivaair.pe/ica.jpg").estado(false)
                .build();

        DestinoRequest request = crearRequest(
                "  Ica  ", "  Ica, Perú  ", "  Dunas y oasis  ",
                "  Descripción actualizada  ", "   ");

        when(destinoRepository.findById(3L)).thenReturn(Optional.of(existente));
        when(destinoRepository.existsByNombreIgnoreCaseAndUbicacionIgnoreCaseAndIdDestinoNot("Ica", "Ica, Perú", 3L))
                .thenReturn(false);
        when(destinoRepository.save(existente)).thenReturn(existente);

        DestinoResponse response = destinoService.actualizar(3L, request);

        // El destino mantiene su id y sigue inactivo (no se reactiva al editar).
        assertThat(response.getIdDestino()).isEqualTo(3L);
        assertThat(response.getSubtitulo()).isEqualTo("Dunas y oasis");
        assertThat(response.getDescripcion()).isEqualTo("Descripción actualizada");
        assertThat(response.getImagenUrl()).isNull();
        assertThat(response.getEstado()).isFalse();
    }

    @Test
    void caD0403_actualizarRechazaDuplicadoDeOtroDestinoSinModificarDatos() {
        Destino existente = Destino.builder()
                .idDestino(3L).nombre("Ica").ubicacion("Ica, Perú")
                .subtitulo("Oasis").descripcion("Original").estado(true)
                .build();

        DestinoRequest request = crearRequest(
                "Cusco", "Cusco, Perú", "Otro", "Intento duplicado", null);

        when(destinoRepository.findById(3L)).thenReturn(Optional.of(existente));
        when(destinoRepository.existsByNombreIgnoreCaseAndUbicacionIgnoreCaseAndIdDestinoNot("Cusco", "Cusco, Perú", 3L))
                .thenReturn(true);

        assertThatThrownBy(() -> destinoService.actualizar(3L, request))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        // Confirmamos que no se alteró el registro en memoria ni se guardó.
        assertThat(existente.getNombre()).isEqualTo("Ica");
        verify(destinoRepository, never()).save(any());
    }

    @Test
    void caD0404_actualizarLanza404SiDestinoNoExiste() {
        when(destinoRepository.findById(404L)).thenReturn(Optional.empty());

        DestinoRequest request = crearRequest("Arequipa", "Arequipa, Perú", "Blanca", "Volcanes", null);

        assertThatThrownBy(() -> destinoService.actualizar(404L, request))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);

        verify(destinoRepository, never()).save(any());
    }

    @Test
    void caD0501_caD0502_caD0503_cambiarEstadoEsExplicitoEIdempotente() {
        Destino destino = Destino.builder()
                .idDestino(7L).nombre("Trujillo").ubicacion("La Libertad, Perú")
                .subtitulo("Eterna primavera").descripcion("Chan Chan")
                .imagenUrl("https://cdn.vivaair.pe/trujillo.jpg").estado(true)
                .build();

        when(destinoRepository.findById(7L)).thenReturn(Optional.of(destino));
        when(destinoRepository.save(destino)).thenReturn(destino);

        // Desactivar (true -> false) conservando datos.
        DestinoResponse desactivado = destinoService.cambiarEstado(7L, crearEstadoRequest(false));
        assertThat(desactivado.getEstado()).isFalse();
        assertThat(desactivado.getNombre()).isEqualTo("Trujillo");

        // Repetir desactivación (false -> false): no invierte el estado.
        DestinoResponse repetido = destinoService.cambiarEstado(7L, crearEstadoRequest(false));
        assertThat(repetido.getEstado()).isFalse();

        // Reactivar (false -> true).
        DestinoResponse reactivado = destinoService.cambiarEstado(7L, crearEstadoRequest(true));
        assertThat(reactivado.getEstado()).isTrue();
    }

    @Test
    void caD0505_cambiarEstadoLanza404SiDestinoNoExiste() {
        when(destinoRepository.findById(888L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> destinoService.cambiarEstado(888L, crearEstadoRequest(false)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);

        verify(destinoRepository, never()).save(any());
    }
}
