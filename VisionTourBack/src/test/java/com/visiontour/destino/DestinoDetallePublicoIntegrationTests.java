package com.visiontour.destino;

import com.visiontour.destino.entity.Destino;
import com.visiontour.destino.repository.DestinoRepository;
import com.visiontour.paquete.entity.PaqueteTuristico;
import com.visiontour.paquete.enums.EstadoPaquete;
import com.visiontour.paquete.repository.PaqueteRepository;
import com.visiontour.support.JwtTestInitializer;
import java.math.BigDecimal;
import java.time.LocalDateTime;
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

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas de integración pública para HU-CD02 (detalle de destino y paquetes publicados asociados).
 * Verifica la reutilización de GET /api/public/destinos/{id} y GET /api/public/paquetes?destinoId={id}.
 */
@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = JwtTestInitializer.class)
@Transactional
class DestinoDetallePublicoIntegrationTests {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private DestinoRepository destinoRepository;

    @Autowired
    private PaqueteRepository paqueteRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void caCd0201_destinoActivoDevuelveDatosRegistradosEnConsultaPublica() throws Exception {
        Destino cusco = guardarDestino("Cusco HU-CD02", "Cusco, Perú", "Capital histórica",
                "Descubre la herencia inca.", "https://cdn.vivaperu.pe/cusco.jpg", true);

        mockMvc.perform(get("/api/public/destinos/{id}", cusco.getIdDestino()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idDestino").value(cusco.getIdDestino()))
                .andExpect(jsonPath("$.nombre").value(cusco.getNombre()))
                .andExpect(jsonPath("$.ubicacion").value("Cusco, Perú"))
                .andExpect(jsonPath("$.subtitulo").value("Capital histórica"))
                .andExpect(jsonPath("$.descripcion").value("Descubre la herencia inca."))
                .andExpect(jsonPath("$.imagenUrl").value("https://cdn.vivaperu.pe/cusco.jpg"))
                .andExpect(jsonPath("$.estado").value(true));
    }

    @Test
    void caCd0202_paquetesAsociadosDevuelveSoloPublicadosDelDestinoConsultado() throws Exception {
        Destino cusco = guardarDestino("Cusco Paquetes", "Cusco, Perú", "Ciudad imperial",
                "Historia y paisajes.", null, true);
        Destino arequipa = guardarDestino("Arequipa Paquetes", "Arequipa, Perú", "Ciudad blanca",
                "Volcanes y gastronomía.", null, true);

        PaqueteTuristico publicadoCusco = guardarPaquete(cusco, "Machu Picchu Clásico",
                EstadoPaquete.PUBLICADO, new BigDecimal("799.00"), 3);
        // Paquete inactivo del mismo destino: NO debe aparecer en la consulta pública.
        guardarPaquete(cusco, "Machu Picchu Retirado", EstadoPaquete.INACTIVO, new BigDecimal("650.00"), 2);
        // Paquete publicado de otro destino: NO debe aparecer al filtrar por Cusco.
        guardarPaquete(arequipa, "Cañón del Colca", EstadoPaquete.PUBLICADO, new BigDecimal("520.00"), 2);

        mockMvc.perform(get("/api/public/paquetes")
                        .param("destinoId", String.valueOf(cusco.getIdDestino()))
                        .param("page", "0")
                        .param("size", "12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(publicadoCusco.getId()))
                .andExpect(jsonPath("$.content[0].nombre").value("Machu Picchu Clásico"))
                .andExpect(jsonPath("$.content[0].estado").value("PUBLICADO"))
                .andExpect(jsonPath("$.content[0].duracionDias").value(3))
                .andExpect(jsonPath("$.content[0].duracionNoches").value(2));
    }

    @Test
    void caCd0203_destinoActivoSinPaquetesPublicadosMantieneDetalleYDevuelveListaVacia() throws Exception {
        Destino paracas = guardarDestino("Paracas Sin Paquetes", "Ica, Perú", "Reserva nacional",
                "Mar y desierto.", null, true);
        // Incluso con un paquete inactivo asociado, el listado público debe quedar vacío.
        guardarPaquete(paracas, "Islas Ballestas Inactivo", EstadoPaquete.INACTIVO, new BigDecimal("290.00"), 1);

        mockMvc.perform(get("/api/public/destinos/{id}", paracas.getIdDestino()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value(paracas.getNombre()));

        mockMvc.perform(get("/api/public/paquetes")
                        .param("destinoId", String.valueOf(paracas.getIdDestino()))
                        .param("page", "0")
                        .param("size", "12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void caCd0204_destinoInactivoOInexistenteDevuelve404EnConsultaPublica() throws Exception {
        Destino inactivo = guardarDestino("Puno Inactivo", "Puno, Perú", "Lago Titicaca",
                "Destino temporalmente desactivado.", null, false);

        mockMvc.perform(get("/api/public/destinos/{id}", inactivo.getIdDestino()))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/public/destinos/{id}", 999_999L))
                .andExpect(status().isNotFound());
    }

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

    private PaqueteTuristico guardarPaquete(Destino destino, String nombre, EstadoPaquete estado,
                                            BigDecimal precio, int duracionDias) {
        PaqueteTuristico paquete = new PaqueteTuristico();
        paquete.setDestino(destino);
        paquete.setNombre(nombre);
        paquete.setSubtitulo("Experiencia guiada");
        paquete.setDescripcion("Descripción completa del paquete turístico.");
        paquete.setPrecio(precio);
        paquete.setDuracionDias(duracionDias);
        paquete.setImagenPrincipal("portada-" + UUID.randomUUID() + ".png");
        paquete.setEstado(estado);
        paquete.setFechaCreacion(LocalDateTime.of(2026, 12, 10, 10, 0, 0));
        return paqueteRepository.saveAndFlush(paquete);
    }
}
