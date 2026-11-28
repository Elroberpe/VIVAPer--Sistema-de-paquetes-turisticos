package com.visiontour.paquete.controller;

import com.visiontour.destino.entity.Destino;
import com.visiontour.destino.repository.DestinoRepository;
import com.visiontour.proveedor.entity.Proveedor;
import com.visiontour.proveedor.entity.ProveedorServicio;
import com.visiontour.proveedor.repository.ProveedorRepository;
import com.visiontour.proveedor.repository.ProveedorServicioRepository;
import com.visiontour.reserva.dto.DisponibilidadSalidaResponse;
import com.visiontour.reserva.service.DisponibilidadSalidaService;
import com.visiontour.security.jwt.AccessTokenService;
import com.visiontour.servicio.entity.Servicio;
import com.visiontour.servicio.repository.ServicioRepository;
import com.visiontour.support.JwtTestInitializer;
import com.visiontour.usuario.entity.Usuario;
import com.visiontour.usuario.enums.EstadoUsuario;
import com.visiontour.usuario.enums.RolNombre;
import com.visiontour.usuario.repository.RolRepository;
import com.visiontour.usuario.repository.UsuarioRepository;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = JwtTestInitializer.class)
@Transactional
class PaqueteControllerIntegrationTests {

    @Autowired WebApplicationContext context;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired RolRepository rolRepository;
    @Autowired AccessTokenService accessTokenService;
    @Autowired DestinoRepository destinoRepository;
    @Autowired ProveedorRepository proveedorRepository;
    @Autowired ServicioRepository servicioRepository;
    @Autowired ProveedorServicioRepository proveedorServicioRepository;
    @Autowired JsonMapper jsonMapper;

    @MockitoBean
    DisponibilidadSalidaService disponibilidadSalidaService;

    private MockMvc mockMvc;
    private String tokenAdmin;
    private String tokenCliente;
    private Long destinoActivoId;
    private Long proveedorServicioId;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        tokenAdmin = generarToken(RolNombre.ADMIN);
        tokenCliente = generarToken(RolNombre.CLIENTE);

        Destino destino = destinoRepository.saveAndFlush(Destino.builder()
                .nombre("Cusco Test " + UUID.randomUUID().toString().substring(0, 6))
                .ubicacion("Cusco")
                .subtitulo("Capital histórica")
                .descripcion("Destino de prueba")
                .estado(true)
                .build());
        destinoActivoId = destino.getIdDestino();

        Servicio servicio = servicioRepository.saveAndFlush(Servicio.builder()
                .nombre("Transporte Test " + UUID.randomUUID().toString().substring(0, 6))
                .descripcion("Servicio de prueba")
                .estado(true)
                .build());

        Proveedor proveedor = new Proveedor();
        proveedor.setRuc("20" + String.format("%09d", Math.abs(UUID.randomUUID().hashCode() % 1_000_000_000)));
        proveedor.setNombre("Turismo Test");
        proveedor.setEncargado("Ana");
        proveedor.setTelefono("999888777");
        proveedor.setEstado(true);
        proveedor.getServicios().add(servicio);
        proveedor = proveedorRepository.saveAndFlush(proveedor);

        final Long provId = proveedor.getIdProveedor();
        final Long servId = servicio.getIdServicio();
        ProveedorServicio ps = proveedorServicioRepository.findActivasConProveedorYServicio().stream()
                .filter(item -> item.getProveedor().getIdProveedor().equals(provId)
                        && item.getServicio().getIdServicio().equals(servId))
                .findFirst()
                .orElseThrow();
        proveedorServicioId = ps.getId();

        when(disponibilidadSalidaService.consultar(anyLong(), any()))
                .thenReturn(new DisponibilidadSalidaResponse(15, 15, true));
    }

    @Test
    void flujoCompletoAdminYCatalogoPublicoEImagenConSeguridad() throws Exception {
        LocalDate fechaSalida = LocalDate.now(ZoneId.of("America/Lima")).plusDays(10);
        String datosJson = """
                {
                  "nombre": "Machu Picchu Test",
                  "subtitulo": "Maravilla inca",
                  "descripcion": "Paquete turístico de dos días",
                  "destinoId": %d,
                  "precio": 799.00,
                  "duracionDias": 2,
                  "servicios": [{"proveedorServicioId": %d}],
                  "itinerario": [
                    {"numeroDia": 1, "descripcion": "Llegada"},
                    {"numeroDia": 2, "descripcion": "Tour guiado"}
                  ],
                  "salidas": [{"fechaSalida": "%s", "cuposTotales": 15}]
                }
                """.formatted(destinoActivoId, proveedorServicioId, fechaSalida);

        var partDatos = new MockMultipartFile("datos", "", MediaType.APPLICATION_JSON_VALUE,
                datosJson.getBytes(StandardCharsets.UTF_8));
        var partImagen = new MockMultipartFile("imagen", "machu.png", MediaType.IMAGE_PNG_VALUE, crearPng());

        // Sin autenticación -> 401
        mockMvc.perform(multipart("/api/paquetes").file(partDatos).file(partImagen))
                .andExpect(status().isUnauthorized());

        // Con rol CLIENTE -> 403
        mockMvc.perform(multipart("/api/paquetes").file(partDatos).file(partImagen)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCliente))
                .andExpect(status().isForbidden());

        // Con rol ADMIN -> 201 + Location
        String respuestaCrear = mockMvc.perform(multipart("/api/paquetes").file(partDatos).file(partImagen)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdmin))
                .andExpect(status().isCreated())
                .andExpect(header().exists(HttpHeaders.LOCATION))
                .andExpect(jsonPath("$.estado").value("PUBLICADO"))
                .andExpect(jsonPath("$.duracionNoches").value(1))
                .andReturn().getResponse().getContentAsString();

        long paqueteId = jsonMapper.readTree(respuestaCrear).get("id").asLong();

        // Catálogo público sin token lista y muestra detalle sin proveedores
        mockMvc.perform(get("/api/public/paquetes").param("buscar", "Machu Picchu Test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)));

        mockMvc.perform(get("/api/public/paquetes/" + paqueteId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.servicios", hasSize(1)))
                .andExpect(jsonPath("$.servicios[0].proveedor").doesNotExist());

        // Imagen accesible públicamente mientras está PUBLICADO con headers de seguridad
        mockMvc.perform(get("/api/paquetes/" + paqueteId + "/imagen"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/png"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "inline"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));

        // Wizard proveedores-servicios para ADMIN
        mockMvc.perform(get("/api/paquetes/proveedores-servicios")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].proveedorServicioId").isNumber());

        // Agregar nueva salida -> 201
        LocalDate nuevaFecha = fechaSalida.plusDays(5);
        mockMvc.perform(post("/api/paquetes/" + paqueteId + "/salidas")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fechaSalida\":\"" + nuevaFecha + "\",\"cuposTotales\":20}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fechaSalida").value(nuevaFecha.toString()));

        // Desactivar paquete -> 200
        mockMvc.perform(patch("/api/paquetes/" + paqueteId + "/estado")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estado\":\"INACTIVO\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("INACTIVO"));

        // Una vez INACTIVO: detalle público -> 404, imagen público -> 404, imagen ADMIN -> 200
        mockMvc.perform(get("/api/public/paquetes/" + paqueteId))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/paquetes/" + paqueteId + "/imagen"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/paquetes/" + paqueteId + "/imagen")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdmin))
                .andExpect(status().isOk());
    }

    private String generarToken(RolNombre rol) {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        Usuario usuario = usuarioRepository.saveAndFlush(new Usuario(
                "Test", "Paquete", "paq_" + rol.name() + "_" + sufijo,
                "999111222", "paq_" + sufijo + "@example.com", "secreto",
                EstadoUsuario.ACTIVO, rolRepository.findByNombre(rol).orElseThrow()
        ));
        return accessTokenService.generar(usuario.getId());
    }

    private byte[] crearPng() throws IOException {
        BufferedImage imagen = new BufferedImage(6, 6, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = imagen.createGraphics();
        g.setColor(Color.GREEN);
        g.fillRect(0, 0, 6, 6);
        g.dispose();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(imagen, "png", baos);
        return baos.toByteArray();
    }
}
