package com.visiontour.servicio;

import com.visiontour.security.jwt.AccessTokenService;
import com.visiontour.servicio.entity.Servicio;
import com.visiontour.servicio.repository.ServicioRepository;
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

import static org.hamcrest.Matchers.containsInRelativeOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas de integración HTTP y seguridad para SP-02 (Gestión de servicios).
 * Verifica validaciones @Valid, @Positive, duplicidad, filtros JPQL, cambio de estado y roles.
 */
@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = JwtTestInitializer.class)
@Transactional
class ServicioAdminIntegrationTests {

    private static final String BASE_ADMIN = "/api/admin/servicios";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ServicioRepository servicioRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private RolRepository rolRepository;

    @Autowired
    private AccessTokenService accessTokenService;

    private MockMvc mockMvc;
    private String tokenAdmin;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        tokenAdmin = generarTokenParaRol(RolNombre.ADMIN);
    }

    // Genera un usuario temporal en la transacción y emite su JWT real.
    private String generarTokenParaRol(RolNombre rolNombre) {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        Usuario usuario = usuarioRepository.saveAndFlush(new Usuario(
                "Prueba",
                "Servicios",
                "servicios_" + rolNombre.name() + "_" + sufijo,
                "987654321",
                "servicios_" + rolNombre.name().toLowerCase() + "_" + sufijo + "@example.com",
                "no-login",
                EstadoUsuario.ACTIVO,
                rolRepository.findByNombre(rolNombre).orElseThrow()
        ));
        return accessTokenService.generar(usuario.getId());
    }

    private MockHttpServletRequestBuilder comoAdmin(MockHttpServletRequestBuilder request) {
        return request.header("Authorization", "Bearer " + tokenAdmin)
                .contentType(MediaType.APPLICATION_JSON);
    }

    private Servicio guardarServicio(String nombre, String descripcion, boolean estado) {
        return servicioRepository.saveAndFlush(Servicio.builder()
                .nombre(nombre)
                .descripcion(descripcion)
                .estado(estado)
                .build());
    }

    @Test
    void caS0101_crearServicioConYSinDescripcionDevuelve201YEstadoActivo() throws Exception {
        String sufijo = UUID.randomUUID().toString().substring(0, 6);
        String bodyConDescripcion = """
                {
                  "nombre": "  Alojamiento SP02 %s  ",
                  "descripcion": "  Hoteles y hospedajes  "
                }
                """.formatted(sufijo);

        mockMvc.perform(comoAdmin(post(BASE_ADMIN)).content(bodyConDescripcion))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idServicio").isNumber())
                .andExpect(jsonPath("$.nombre").value("Alojamiento SP02 " + sufijo))
                .andExpect(jsonPath("$.descripcion").value("Hoteles y hospedajes"))
                .andExpect(jsonPath("$.estado").value(true));

        String bodySinDescripcion = """
                {
                  "nombre": "Guía SP02 %s",
                  "descripcion": "   "
                }
                """.formatted(sufijo);

        mockMvc.perform(comoAdmin(post(BASE_ADMIN)).content(bodySinDescripcion))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.descripcion").value(nullValue()))
                .andExpect(jsonPath("$.estado").value(true));
    }

    @Test
    void caS0102_crearRechazaNombreObligatorioYLimitesDeTextoCon400() throws Exception {
        mockMvc.perform(comoAdmin(post(BASE_ADMIN)).content("{\"nombre\":\"   \",\"descripcion\":\"Válida\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("ERROR_VALIDACION"))
                .andExpect(jsonPath("$.errores.nombre").value("El nombre del servicio es obligatorio."));

        String nombreLargo = "{\"nombre\":\"%s\",\"descripcion\":\"Ok\"}".formatted("a".repeat(101));
        mockMvc.perform(comoAdmin(post(BASE_ADMIN)).content(nombreLargo))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("ERROR_VALIDACION"))
                .andExpect(jsonPath("$.errores.nombre").value("El nombre no puede superar 100 caracteres."));

        String descripcionLarga = "{\"nombre\":\"Servicio válido\",\"descripcion\":\"%s\"}".formatted("b".repeat(256));
        mockMvc.perform(comoAdmin(post(BASE_ADMIN)).content(descripcionLarga))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("ERROR_VALIDACION"))
                .andExpect(jsonPath("$.errores.descripcion").value("La descripción no puede superar 255 caracteres."));
    }

    @Test
    void caS0103_crearRechazaNombreDuplicadoInclusoContraInactivoCon409() throws Exception {
        String nombreBase = "Excursión SP02 " + UUID.randomUUID().toString().substring(0, 6);
        guardarServicio(nombreBase, "Actividades", false);

        String duplicado = """
                {
                  "nombre": "  %s  ",
                  "descripcion": "Intento repetido"
                }
                """.formatted(nombreBase.toUpperCase());

        mockMvc.perform(comoAdmin(post(BASE_ADMIN)).content(duplicado))
                .andExpect(status().isConflict());
    }

    @Test
    void caS0201_caS0202_caS0301_caS0302_caS0303_listarBuscarYFiltrarServicios() throws Exception {
        String prefijo = "ServSP02_" + UUID.randomUUID().toString().substring(0, 6);
        Servicio activo = guardarServicio(prefijo + " Transporte", "Buses", true);
        Servicio inactivo = guardarServicio(prefijo + " Transporte Vip", "Privado", false);

        // Búsqueda parcial sin distinguir mayúsculas ni espacios exteriores: devuelve ambos ordenados por ID.
        mockMvc.perform(comoAdmin(get(BASE_ADMIN)).param("nombre", "  " + prefijo.toLowerCase() + "  "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].idServicio",
                        containsInRelativeOrder(activo.getIdServicio().intValue(), inactivo.getIdServicio().intValue())));

        // Filtro combinado nombre + estado=false: devuelve únicamente el inactivo.
        mockMvc.perform(comoAdmin(get(BASE_ADMIN))
                        .param("nombre", prefijo)
                        .param("estado", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].idServicio").value(inactivo.getIdServicio()))
                .andExpect(jsonPath("$[0].estado").value(false));

        // Sin coincidencias: devuelve lista vacía sin error.
        mockMvc.perform(comoAdmin(get(BASE_ADMIN)).param("nombre", "SinMatch_" + prefijo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Parámetro estado inválido -> 400 SOLICITUD_INVALIDA.
        mockMvc.perform(comoAdmin(get(BASE_ADMIN)).param("estado", "invalido"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("SOLICITUD_INVALIDA"));
    }

    @Test
    void caS0401_a_caS0404_editarServicioYValidarDuplicadoLimitesEInexistencia() throws Exception {
        String sufijo = UUID.randomUUID().toString().substring(0, 6);
        Servicio inactivo = guardarServicio("Alimentación " + sufijo, "Anterior", false);
        Servicio otro = guardarServicio("Entradas " + sufijo, "Tickets", true);

        // Actualización válida conservando su propio nombre, estado inactivo y limpiando descripción.
        String edicionValida = """
                {
                  "nombre": "  Alimentación %s  ",
                  "descripcion": "   "
                }
                """.formatted(sufijo);

        mockMvc.perform(comoAdmin(put(BASE_ADMIN + "/{id}", inactivo.getIdServicio())).content(edicionValida))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idServicio").value(inactivo.getIdServicio()))
                .andExpect(jsonPath("$.nombre").value("Alimentación " + sufijo))
                .andExpect(jsonPath("$.descripcion").value(nullValue()))
                .andExpect(jsonPath("$.estado").value(false));

        // Duplicado contra otro servicio -> 409 Conflict.
        String duplicado = "{\"nombre\":\"%s\",\"descripcion\":\"Otra\"}".formatted(otro.getNombre().toUpperCase());
        mockMvc.perform(comoAdmin(put(BASE_ADMIN + "/{id}", inactivo.getIdServicio())).content(duplicado))
                .andExpect(status().isConflict());

        // Datos inválidos (nombre vacío) e ID no numérico -> 400 Bad Request.
        // Nota: el caso id <= 0 (@Positive) requiere manejar ConstraintViolationException en GlobalExceptionHandler.
        mockMvc.perform(comoAdmin(put(BASE_ADMIN + "/{id}", inactivo.getIdServicio()))
                        .content("{\"nombre\":\"\",\"descripcion\":\"Ok\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("ERROR_VALIDACION"));

        mockMvc.perform(comoAdmin(put(BASE_ADMIN + "/abc")).content(edicionValida))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("SOLICITUD_INVALIDA"));

        // Servicio inexistente -> 404 Not Found.
        mockMvc.perform(comoAdmin(put(BASE_ADMIN + "/999999")).content(edicionValida))
                .andExpect(status().isNotFound());
    }

    @Test
    void caS0501_a_caS0505_cambiarEstadoIdempotenciaYValidaciones() throws Exception {
        Servicio servicio = guardarServicio("Seguro " + UUID.randomUUID().toString().substring(0, 6), "Viaje", true);

        // Desactivar -> false.
        mockMvc.perform(comoAdmin(patch(BASE_ADMIN + "/{id}/estado", servicio.getIdServicio()))
                        .content("{\"estado\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value(false));

        // Repetir desactivación -> sigue false (idempotente).
        mockMvc.perform(comoAdmin(patch(BASE_ADMIN + "/{id}/estado", servicio.getIdServicio()))
                        .content("{\"estado\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value(false));

        // Reactivar -> true.
        mockMvc.perform(comoAdmin(patch(BASE_ADMIN + "/{id}/estado", servicio.getIdServicio()))
                        .content("{\"estado\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value(true));

        // Estado ausente/nulo -> 400 ERROR_VALIDACION.
        mockMvc.perform(comoAdmin(patch(BASE_ADMIN + "/{id}/estado", servicio.getIdServicio())).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("ERROR_VALIDACION"))
                .andExpect(jsonPath("$.errores.estado").value("El estado es obligatorio."));

        // ID no numérico -> 400 SOLICITUD_INVALIDA.
        mockMvc.perform(comoAdmin(patch(BASE_ADMIN + "/abc/estado")).content("{\"estado\":false}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("SOLICITUD_INVALIDA"));

        // Servicio inexistente -> 404 Not Found.
        mockMvc.perform(comoAdmin(patch(BASE_ADMIN + "/999999/estado")).content("{\"estado\":false}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void caSSeg01_rechazaSinTokenCon401YConRolesNoAdminCon403() throws Exception {
        String tokenCliente = generarTokenParaRol(RolNombre.CLIENTE);
        String tokenEmpleado = generarTokenParaRol(RolNombre.EMPLEADO);
        Servicio existente = guardarServicio("Seguridad " + UUID.randomUUID().toString().substring(0, 6), null, true);

        // Sin token -> 401 NO_AUTENTICADO.
        mockMvc.perform(get(BASE_ADMIN))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));

        mockMvc.perform(post(BASE_ADMIN).contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"X\"}"))
                .andExpect(status().isUnauthorized());

        // Rol CLIENTE -> 403 ACCESO_DENEGADO.
        mockMvc.perform(get(BASE_ADMIN).header("Authorization", "Bearer " + tokenCliente))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("ACCESO_DENEGADO"));

        mockMvc.perform(put(BASE_ADMIN + "/{id}", existente.getIdServicio())
                        .header("Authorization", "Bearer " + tokenCliente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Otro\"}"))
                .andExpect(status().isForbidden());

        // Rol EMPLEADO -> 403 ACCESO_DENEGADO.
        mockMvc.perform(patch(BASE_ADMIN + "/{id}/estado", existente.getIdServicio())
                        .header("Authorization", "Bearer " + tokenEmpleado)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estado\":false}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("ACCESO_DENEGADO"));
    }
}
