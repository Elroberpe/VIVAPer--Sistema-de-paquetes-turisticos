package com.visiontour.destino;

import com.visiontour.destino.entity.Destino;
import com.visiontour.destino.repository.DestinoRepository;
import com.visiontour.support.JwtTestInitializer;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.containsInRelativeOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas de integración pública para SP-05 (HU-CD01: catálogo público de destinos
 * y validación de identificador inválido en HU-CD02).
 */
@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = JwtTestInitializer.class)
@Transactional
class DestinoCatalogoPublicoIntegrationTests {

    private static final String BASE_PUBLIC = "/api/public/destinos";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private DestinoRepository destinoRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    // Helper para insertar destinos temporales que se revierten al terminar cada test (@Transactional).
    private Destino guardarDestino(String prefijoNombre, String ubicacion, String subtitulo,
            String descripcion, String imagenUrl, boolean estado) {
        String sufijo = UUID.randomUUID().toString().substring(0, 6);
        return destinoRepository.saveAndFlush(Destino.builder()
                .nombre(prefijoNombre + " " + sufijo)
                .ubicacion(ubicacion)
                .subtitulo(subtitulo)
                .descripcion(descripcion)
                .imagenUrl(imagenUrl)
                .estado(estado)
                .build());
    }

    @Test
    void caCd0101_consultaPublicaSinAutenticacionDevuelveDestinosActivosConCamposYOrdenAscendente() throws Exception {
        // Desactivamos registros previos para verificar orden y campos exactos con nuestros destinos de prueba.
        destinoRepository.findAll().forEach(d -> d.setEstado(false));
        destinoRepository.flush();

        Destino primero = guardarDestino("Cusco Público", "Cusco, Perú", "Ciudad imperial",
                "Descubre Machu Picchu.", "https://cdn.vivaair.pe/cusco.jpg", true);
        Destino segundo = guardarDestino("Arequipa Público", "Arequipa, Perú", "Ciudad blanca",
                "Volcanes y gastronomía.", null, true);

        mockMvc.perform(get(BASE_PUBLIC))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].idDestino",
                        containsInRelativeOrder(primero.getIdDestino().intValue(), segundo.getIdDestino().intValue())))
                .andExpect(jsonPath("$[0].idDestino").value(primero.getIdDestino()))
                .andExpect(jsonPath("$[0].nombre").value(primero.getNombre()))
                .andExpect(jsonPath("$[0].ubicacion").value("Cusco, Perú"))
                .andExpect(jsonPath("$[0].subtitulo").value("Ciudad imperial"))
                .andExpect(jsonPath("$[0].descripcion").value("Descubre Machu Picchu."))
                .andExpect(jsonPath("$[0].imagenUrl").value("https://cdn.vivaair.pe/cusco.jpg"))
                .andExpect(jsonPath("$[0].estado").value(true));
    }

    @Test
    void caCd0102_consultaPublicaExcluyeDestinosInactivos() throws Exception {
        Destino activo = guardarDestino("Paracas Activo", "Ica, Perú", "Reserva nacional",
                "Mar y fauna marina.", null, true);
        Destino inactivo = guardarDestino("Puno Inactivo", "Puno, Perú", "Lago Titicaca",
                "Temporalmente inactivo.", null, false);

        mockMvc.perform(get(BASE_PUBLIC))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].nombre", hasItem(activo.getNombre())))
                .andExpect(jsonPath("$[*].nombre", not(hasItem(inactivo.getNombre()))));
    }

    @Test
    void caCd0103_catalogoPublicoVacioDevuelveListaVaciaSinError() throws Exception {
        // Dejamos todos los destinos inactivos para simular ausencia total de destinos activos.
        destinoRepository.findAll().forEach(d -> d.setEstado(false));
        destinoRepository.flush();

        mockMvc.perform(get(BASE_PUBLIC))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void caCd0204_detallePublicoConIdentificadorNoNumericoDevuelve400() throws Exception {
        mockMvc.perform(get(BASE_PUBLIC + "/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("SOLICITUD_INVALIDA"));
    }
}
