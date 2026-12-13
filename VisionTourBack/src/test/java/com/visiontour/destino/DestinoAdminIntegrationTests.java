package com.visiontour.destino;

import com.visiontour.destino.entity.Destino;
import com.visiontour.destino.repository.DestinoRepository;
import com.visiontour.security.jwt.AccessTokenService;
import com.visiontour.support.JwtTestInitializer;
import com.visiontour.usuario.entity.Usuario;
import com.visiontour.usuario.enums.EstadoUsuario;
import com.visiontour.usuario.enums.RolNombre;
import com.visiontour.usuario.repository.RolRepository;
import com.visiontour.usuario.repository.UsuarioRepository;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import static org.hamcrest.Matchers.containsInRelativeOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas de integración HTTP y seguridad para SP-01 (Gestión administrativa de destinos).
 * Verifica validaciones @Valid, duplicidad, filtros, cambio de estado, visibilidad pública y roles.
 */
@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = JwtTestInitializer.class)
@Transactional
class DestinoAdminIntegrationTests {

    private static final String BASE_ADMIN = "/api/admin/destinos";
    private static final String BASE_PUBLIC = "/api/public/destinos";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private DestinoRepository destinoRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private RolRepository rolRepository;

    @Autowired
    private AccessTokenService accessTokenService;

    @Autowired
    private JsonMapper jsonMapper;

    private MockMvc mockMvc;
    private String tokenAdmin;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        tokenAdmin = generarTokenParaRol(RolNombre.ADMIN);
    }

    // Genera un usuario temporal en la transacción de prueba y emite su JWT real.
    private String generarTokenParaRol(RolNombre rolNombre) {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        Usuario usuario = usuarioRepository.saveAndFlush(new Usuario(
                "Prueba",
                "Destinos",
                "destinos_" + rolNombre.name() + "_" + sufijo,
                "987654321",
                "destinos_" + rolNombre.name().toLowerCase() + "_" + sufijo + "@example.com",
                "no-login",
                EstadoUsuario.ACTIVO,
                rolRepository.findByNombre(rolNombre).orElseThrow()
        ));
        return accessTokenService.generar(usuario.getId());
    }

    // Helper para adjuntar autorización ADMIN y Content-Type JSON.
    private MockHttpServletRequestBuilder comoAdmin(MockHttpServletRequestBuilder request) {
        return request.header("Authorization", "Bearer " + tokenAdmin)
                .contentType(MediaType.APPLICATION_JSON);
    }

    private Destino guardarDestino(String nombre, String ubicacion, String subtitulo,
            String descripcion, String imagenUrl, boolean estado) {
        return destinoRepository.saveAndFlush(Destino.builder()
                .nombre(nombre)
                .ubicacion(ubicacion)
                .subtitulo(subtitulo)
                .descripcion(descripcion)
                .imagenUrl(imagenUrl)
                .estado(estado)
                .build());
    }

    @Test
    void caD0101_crearDestinoValidoConYSinImagenDevuelve201YEstadoActivo() throws Exception {
        String bodyConImagen = """
                {
                  "nombre": "  Cusco SP01  ",
                  "ubicacion": "  Cusco, Perú  ",
                  "subtitulo": "  Capital histórica  ",
                  "descripcion": "  Descubre el Valle Sagrado.  ",
                  "imagenUrl": "  https://cdn.vivaair.pe/cusco.jpg  "
                }
                """;

        mockMvc.perform(comoAdmin(post(BASE_ADMIN)).content(bodyConImagen))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idDestino").isNumber())
                .andExpect(jsonPath("$.nombre").value("Cusco SP01"))
                .andExpect(jsonPath("$.ubicacion").value("Cusco, Perú"))
                .andExpect(jsonPath("$.subtitulo").value("Capital histórica"))
                .andExpect(jsonPath("$.descripcion").value("Descubre el Valle Sagrado."))
                .andExpect(jsonPath("$.imagenUrl").value("https://cdn.vivaair.pe/cusco.jpg"))
                .andExpect(jsonPath("$.estado").value(true));

        String bodySinImagen = """
                {
                  "nombre": "Paracas SP01",
                  "ubicacion": "Ica, Perú",
                  "subtitulo": "Reserva nacional",
                  "descripcion": "Playas y desierto.",
                  "imagenUrl": "   "
                }
                """;

        mockMvc.perform(comoAdmin(post(BASE_ADMIN)).content(bodySinImagen))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.imagenUrl").value(nullValue()))
                .andExpect(jsonPath("$.estado").value(true));
    }

    @Test
    void caD0102_crearRechazaCamposObligatoriosVaciosYLimitesExcedidosCon400() throws Exception {
        String vacios = """
                {
                  "nombre": "   ",
                  "ubicacion": "",
                  "subtitulo": " ",
                  "descripcion": "   "
                }
                """;

        mockMvc.perform(comoAdmin(post(BASE_ADMIN)).content(vacios))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("ERROR_VALIDACION"))
                .andExpect(jsonPath("$.errores.nombre").value("El nombre es obligatorio"))
                .andExpect(jsonPath("$.errores.ubicacion").value("La ubicación es obligatoria"))
                .andExpect(jsonPath("$.errores.subtitulo").value("El subtítulo es obligatorio"))
                .andExpect(jsonPath("$.errores.descripcion").value("La descripción es obligatoria"));

        String excedidos = """
                {
                  "nombre": "%s",
                  "ubicacion": "%s",
                  "subtitulo": "%s",
                  "descripcion": "Descripción válida",
                  "imagenUrl": "%s"
                }
                """.formatted("a".repeat(101), "b".repeat(151), "c".repeat(101), "d".repeat(501));

        mockMvc.perform(comoAdmin(post(BASE_ADMIN)).content(excedidos))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("ERROR_VALIDACION"))
                .andExpect(jsonPath("$.errores.nombre").value("El nombre no puede superar los 100 caracteres"))
                .andExpect(jsonPath("$.errores.ubicacion").value("La ubicación no puede superar los 150 caracteres"))
                .andExpect(jsonPath("$.errores.subtitulo").value("El subtítulo no puede superar los 100 caracteres"))
                .andExpect(jsonPath("$.errores.imagenUrl").value("La URL de imagen no puede superar los 500 caracteres"));
    }

    @Test
    void caD0103_crearRechazaDuplicadoNombreYUbicacionInclusoConDestinoInactivo() throws Exception {
        guardarDestino("Arequipa SP01", "Arequipa, Perú", "Ciudad blanca", "Volcanes", null, false);

        String duplicado = """
                {
                  "nombre": "  AREQUIPA sp01  ",
                  "ubicacion": " arequipa, perú ",
                  "subtitulo": "Otro subtítulo",
                  "descripcion": "Otra descripción"
                }
                """;

        mockMvc.perform(comoAdmin(post(BASE_ADMIN)).content(duplicado))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CONFLICTO_DATOS"));
    }

    @Test
    void caD0201_caD0202_caD0203_listarYFiltrarDestinosPorNombreYEstado() throws Exception {
        String prefijo = "FiltroSP01_" + UUID.randomUUID().toString().substring(0, 6);
        Destino primero = guardarDestino(prefijo + " Cusco", "Cusco, Perú", "Andes", "Historia", null, true);
        Destino segundo = guardarDestino(prefijo + " Cusco Inactivo", "Cusco, Perú", "Retirado", "Desc", null, false);

        // Sin filtro de estado: devuelve activos e inactivos ordenados por idDestino ascendente.
        mockMvc.perform(comoAdmin(get(BASE_ADMIN)).param("nombre", "  " + prefijo.toLowerCase() + "  "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].idDestino",
                        containsInRelativeOrder(primero.getIdDestino().intValue(), segundo.getIdDestino().intValue())));

        // Filtro combinado nombre + estado=false: devuelve solo el inactivo.
        mockMvc.perform(comoAdmin(get(BASE_ADMIN))
                        .param("nombre", prefijo)
                        .param("estado", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].idDestino").value(segundo.getIdDestino()))
                .andExpect(jsonPath("$[0].estado").value(false));

        // Sin coincidencias: devuelve lista vacía sin error.
        mockMvc.perform(comoAdmin(get(BASE_ADMIN)).param("nombre", "NoExiste_" + prefijo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Parámetro estado inválido: 400 SOLICITUD_INVALIDA.
        mockMvc.perform(comoAdmin(get(BASE_ADMIN)).param("estado", "invalido"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("SOLICITUD_INVALIDA"));
    }

    @Test
    void caD0301_caD0302_consultarDetalleAdminDevuelveInactivoYRechazaInexistenteOInvalido() throws Exception {
        Destino inactivo = guardarDestino("Puno SP01", "Puno, Perú", "Lago", "Titicaca", null, false);

        mockMvc.perform(comoAdmin(get(BASE_ADMIN + "/{id}", inactivo.getIdDestino())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idDestino").value(inactivo.getIdDestino()))
                .andExpect(jsonPath("$.nombre").value("Puno SP01"))
                .andExpect(jsonPath("$.estado").value(false));

        mockMvc.perform(comoAdmin(get(BASE_ADMIN + "/{id}", 999999L)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("RECURSO_NO_ENCONTRADO"));

        mockMvc.perform(comoAdmin(get(BASE_ADMIN + "/abc")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("SOLICITUD_INVALIDA"));
    }

    @Test
    void caD0401_caD0402_caD0403_caD0404_actualizarDestinoYValidarReglas() throws Exception {
        Destino inactivo = guardarDestino(
                "Ica SP01", "Ica, Perú", "Oasis", "Original", "https://cdn.vivaair.pe/ica.jpg", false);
        guardarDestino("Trujillo SP01", "La Libertad, Perú", "Primavera", "Chan Chan", null, true);

        // Actualización válida conservando su propio nombre/ubicación, estado inactivo y limpiando imagenUrl.
        String actualizacionValida = """
                {
                  "nombre": " Ica SP01 ",
                  "ubicacion": " Ica, Perú ",
                  "subtitulo": " Dunas y oasis ",
                  "descripcion": " Descripción actualizada ",
                  "imagenUrl": null
                }
                """;

        mockMvc.perform(comoAdmin(put(BASE_ADMIN + "/{id}", inactivo.getIdDestino())).content(actualizacionValida))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idDestino").value(inactivo.getIdDestino()))
                .andExpect(jsonPath("$.subtitulo").value("Dunas y oasis"))
                .andExpect(jsonPath("$.imagenUrl").value(nullValue()))
                .andExpect(jsonPath("$.estado").value(false));

        // Datos inválidos: 400 ERROR_VALIDACION.
        String invalido = """
                {
                  "nombre": "",
                  "ubicacion": "Ica, Perú",
                  "subtitulo": "Sub",
                  "descripcion": "Desc"
                }
                """;
        mockMvc.perform(comoAdmin(put(BASE_ADMIN + "/{id}", inactivo.getIdDestino())).content(invalido))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("ERROR_VALIDACION"));

        // Duplicado contra otro destino: 409 CONFLICTO_DATOS.
        String duplicado = """
                {
                  "nombre": "trujillo sp01",
                  "ubicacion": "LA LIBERTAD, PERÚ",
                  "subtitulo": "Sub",
                  "descripcion": "Desc"
                }
                """;
        mockMvc.perform(comoAdmin(put(BASE_ADMIN + "/{id}", inactivo.getIdDestino())).content(duplicado))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CONFLICTO_DATOS"));

        // Destino inexistente: 404 RECURSO_NO_ENCONTRADO.
        mockMvc.perform(comoAdmin(put(BASE_ADMIN + "/{id}", 999999L)).content(actualizacionValida))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("RECURSO_NO_ENCONTRADO"));
    }

    @Test
    void caD0501_a_caD0505_cambiarEstadoYVerificarVisibilidadPublica() throws Exception {
        String nombreUnico = "Tarapoto SP01 " + UUID.randomUUID().toString().substring(0, 6);
        String bodyCrear = """
                {
                  "nombre": "%s",
                  "ubicacion": "San Martín, Perú",
                  "subtitulo": "Selva alta",
                  "descripcion": "Cataratas y naturaleza."
                }
                """.formatted(nombreUnico);

        String creadoJson = mockMvc.perform(comoAdmin(post(BASE_ADMIN)).content(bodyCrear))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long idDestino = jsonMapper.readTree(creadoJson).get("idDestino").asLong();

        // Desactivar -> desaparece del catálogo público y el detalle público responde 404.
        mockMvc.perform(comoAdmin(patch(BASE_ADMIN + "/{id}/estado", idDestino)).content("{\"estado\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value(false));

        mockMvc.perform(get(BASE_PUBLIC))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].nombre", not(hasItem(nombreUnico))));

        mockMvc.perform(get(BASE_PUBLIC + "/{id}", idDestino))
                .andExpect(status().isNotFound());

        // Idempotencia: repetir false mantiene false.
        mockMvc.perform(comoAdmin(patch(BASE_ADMIN + "/{id}/estado", idDestino)).content("{\"estado\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value(false));

        // Reactivar -> vuelve a aparecer en el catálogo público.
        mockMvc.perform(comoAdmin(patch(BASE_ADMIN + "/{id}/estado", idDestino)).content("{\"estado\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value(true));

        mockMvc.perform(get(BASE_PUBLIC))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].nombre", hasItem(nombreUnico)));

        // Estado ausente/nulo -> 400 ERROR_VALIDACION.
        mockMvc.perform(comoAdmin(patch(BASE_ADMIN + "/{id}/estado", idDestino)).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("ERROR_VALIDACION"))
                .andExpect(jsonPath("$.errores.estado").value("El estado es obligatorio"));

        // Destino inexistente -> 404 RECURSO_NO_ENCONTRADO.
        mockMvc.perform(comoAdmin(patch(BASE_ADMIN + "/{id}/estado", 999999L)).content("{\"estado\":false}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("RECURSO_NO_ENCONTRADO"));
    }

    @Test
    void caAutorizacion_rechazaSinTokenCon401YConRolesNoAdminCon403() throws Exception {
        String tokenCliente = generarTokenParaRol(RolNombre.CLIENTE);
        String tokenEmpleado = generarTokenParaRol(RolNombre.EMPLEADO);
        Destino existente = guardarDestino("Piura SP01", "Piura, Perú", "Playas", "Norte", null, true);

        // Sin autenticación -> 401 NO_AUTENTICADO.
        mockMvc.perform(get(BASE_ADMIN))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));

        mockMvc.perform(post(BASE_ADMIN).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());

        // Rol CLIENTE -> 403 ACCESO_DENEGADO en todas las operaciones administrativas.
        mockMvc.perform(get(BASE_ADMIN).header("Authorization", "Bearer " + tokenCliente))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("ACCESO_DENEGADO"));

        mockMvc.perform(get(BASE_ADMIN + "/{id}", existente.getIdDestino())
                        .header("Authorization", "Bearer " + tokenCliente))
                .andExpect(status().isForbidden());

        mockMvc.perform(put(BASE_ADMIN + "/{id}", existente.getIdDestino())
                        .header("Authorization", "Bearer " + tokenCliente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"X\",\"ubicacion\":\"Y\",\"subtitulo\":\"Z\",\"descripcion\":\"W\"}"))
                .andExpect(status().isForbidden());

        // Rol EMPLEADO -> 403 ACCESO_DENEGADO en cambio de estado.
        mockMvc.perform(patch(BASE_ADMIN + "/{id}/estado", existente.getIdDestino())
                        .header("Authorization", "Bearer " + tokenEmpleado)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estado\":false}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("ACCESO_DENEGADO"));
    }
}
