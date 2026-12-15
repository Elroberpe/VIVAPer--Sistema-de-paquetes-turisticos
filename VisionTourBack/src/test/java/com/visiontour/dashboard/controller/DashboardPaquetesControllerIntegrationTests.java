package com.visiontour.dashboard.controller;

import com.visiontour.paquete.entity.SalidaProgramada;
import com.visiontour.reserva.entity.Reserva;
import com.visiontour.reserva.enums.EstadoReserva;
import com.visiontour.support.JwtTestInitializer;
import com.visiontour.usuario.entity.Usuario;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = JwtTestInitializer.class)
@Transactional
class DashboardPaquetesControllerIntegrationTests {

    private static final String URL = "/api/admin/dashboard/paquetes-mas-solicitados";

    private static final String DICIEMBRE = URL + "?anio=2026&mes=12";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager entityManager;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        jdbc.update("""
                insert into usuarios(id, nombre, apellido, usuario, celular, email, password_hash, estado, rol_id)
                values(9000, 'Cliente', 'Prueba', 'ranking-test', '999999999', 'ranking@example.test', 'hash',
                       'ACTIVO', (select id from roles where nombre = 'CLIENTE'))
                """);
        for (int id = 9001; id <= 9008; id++) {
            jdbc.update("""
                    insert into destinos(id_destino, nombre, ubicacion, subtitulo, descripcion, estado)
                    values(?, ?, 'Perú', 'Prueba', 'Prueba', true)
                    """, id, "Destino " + id);
            jdbc.update("""
                    insert into paquetes(id, destino_id, nombre, descripcion, precio, duracion_dias,
                                         imagen_principal, estado, fecha_creacion)
                    values(?, ?, ?, 'Descripción', 400, 2, 'test.png', 'PUBLICADO', CURRENT_TIMESTAMP)
                    """, id, id, "Paquete " + id);
            jdbc.update("""
                    insert into salidas_programadas(id, paquete_id, fecha_salida, cupos_totales, estado)
                    values(?, ?, '2027-01-20', 100, 'DISPONIBLE')
                    """, id, id);
        }
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void limitaACincoOrdenaPorCantidadYDesempataPorId() throws Exception {
        for (int id = 9001; id <= 9008; id++) {
            registrarReserva(id, "CONFIRMADA", 1);
        }
        registrarReserva(9007, "CONFIRMADA", 1);
        registrarReserva(9006, "CONFIRMADA", 1);
        registrarReserva(9006, "CONFIRMADA", 1);

        mockMvc.perform(get(DICIEMBRE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultados", hasSize(5)))
                .andExpect(jsonPath("$.resultados[*].paqueteId", contains(9006, 9007, 9001, 9002, 9003)))
                .andExpect(jsonPath("$.resultados[*].cantidadReservas", contains(3, 2, 1, 1, 1)));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void sumaDistintasSalidasDelMismoPaqueteSinContarViajeros() throws Exception {
        jdbc.update("update salidas_programadas set paquete_id = 9001, fecha_salida = '2027-01-21' where id = 9002");
        registrarReserva(9001, "CONFIRMADA", 5);
        registrarReserva(9002, "CONFIRMADA", 1);

        mockMvc.perform(get(DICIEMBRE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.anio").value(2026))
                .andExpect(jsonPath("$.mes").value(12))
                .andExpect(jsonPath("$.consultadoEn", endsWith("-05:00")))
                .andExpect(jsonPath("$.resultados", hasSize(1)))
                .andExpect(jsonPath("$.resultados[0].paqueteId").value(9001))
                .andExpect(jsonPath("$.resultados[0].nombre").value("Paquete 9001"))
                .andExpect(jsonPath("$.resultados[0].cantidadReservas").value(2));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void cuentaLosCincoEstadosAunqueElDestinoYElPaqueteEstenInactivos() throws Exception {
        for (String estado : new String[]{"CONFIRMADA", "PENDIENTE", "OBSERVADA", "VENCIDA", "CANCELADA"}) {
            registrarReserva(9001, estado, 1);
        }
        jdbc.update("update paquetes set estado = 'INACTIVO' where id = 9001");
        jdbc.update("update destinos set estado = false where id_destino = 9001");

        mockMvc.perform(get(DICIEMBRE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultados", hasSize(1)))
                .andExpect(jsonPath("$.resultados[0].cantidadReservas").value(5));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void separaPaquetesDelMismoNombreYDestinoPorId() throws Exception {
        jdbc.update("update paquetes set nombre = 'Valle Sagrado', destino_id = 9001 where id in (9001, 9002)");
        registrarReserva(9001, "PENDIENTE", 1);
        registrarReserva(9002, "CONFIRMADA", 1);
        registrarReserva(9002, "OBSERVADA", 1);
        registrarReserva(9003, "VENCIDA", 3);

        mockMvc.perform(get(DICIEMBRE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultados", hasSize(3)))
                .andExpect(jsonPath("$.resultados[*].paqueteId", contains(9002, 9001, 9003)))
                .andExpect(jsonPath("$.resultados[*].cantidadReservas", contains(2, 1, 1)))
                .andExpect(jsonPath("$.resultados[0].nombre").value("Valle Sagrado"))
                .andExpect(jsonPath("$.resultados[1].nombre").value("Valle Sagrado"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void usaFechaDeRegistroYRespetaElCambioDeAnio() throws Exception {
        registrarReserva(9001, "CONFIRMADA", 1, "2026-11-30T23:59:59");
        registrarReserva(9002, "CONFIRMADA", 1, "2026-12-01T00:00:00");
        registrarReserva(9003, "CONFIRMADA", 1, "2026-12-31T23:59:59");
        registrarReserva(9004, "CONFIRMADA", 1, "2027-01-01T00:00:00");
        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(get(DICIEMBRE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultados[*].paqueteId", contains(9002, 9003)));
        mockMvc.perform(get(URL + "?anio=2027&mes=1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultados[*].paqueteId", contains(9004)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"?anio=2026", "?mes=12", "?anio=abc&mes=1", "?anio=2026&mes=x",
            "?anio=2019&mes=12", "?anio=2101&mes=1", "?anio=2026&mes=0", "?anio=2026&mes=13"})
    @WithMockUser(roles = "ADMIN")
    void rechazaPeriodosInvalidos(String parametros) throws Exception {
        mockMvc.perform(get(URL + parametros)).andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void devuelveListaVaciaSinReservas() throws Exception {
        mockMvc.perform(get(DICIEMBRE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultados", hasSize(0)));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void conservaElMesOriginalTrasCancelarUnaReserva() throws Exception {
        registrarReserva(9001, "CONFIRMADA", 2);
        entityManager.flush();
        jdbc.update("update reservas set estado = 'CANCELADA' where salida_id = 9001");
        entityManager.clear();

        mockMvc.perform(get(DICIEMBRE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultados[0].paqueteId").value(9001))
                .andExpect(jsonPath("$.resultados[0].cantidadReservas").value(1));
    }

    @Test
    void requiereAutenticacion() throws Exception {
        mockMvc.perform(get(DICIEMBRE)).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "CLIENTE")
    void deniegaAccesoACliente() throws Exception {
        mockMvc.perform(get(DICIEMBRE)).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "EMPLEADO")
    void deniegaAccesoAEmpleado() throws Exception {
        mockMvc.perform(get(DICIEMBRE)).andExpect(status().isForbidden());
    }

    private void registrarReserva(int salidaId, String estado, int personas) {
        registrarReserva(salidaId, estado, personas, "2026-12-15T12:00:00");
    }

    private void registrarReserva(int salidaId, String estado, int personas, String fecha) {
        Reserva reserva = new Reserva();
        reserva.setCliente(entityManager.getReference(Usuario.class, 9000L));
        reserva.setSalida(entityManager.getReference(SalidaProgramada.class, (long) salidaId));
        reserva.setCantidadPersonas(personas);
        reserva.setPrecioUnitario(BigDecimal.valueOf(400));
        reserva.setPrecioTotal(BigDecimal.valueOf(400L * personas));
        reserva.setEstado(EstadoReserva.valueOf(estado));
        reserva.setFechaReserva(LocalDateTime.parse(fecha));
        entityManager.persist(reserva);
    }
}
