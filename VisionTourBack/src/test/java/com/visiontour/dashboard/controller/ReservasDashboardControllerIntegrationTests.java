package com.visiontour.dashboard.controller;

import com.visiontour.support.JwtTestInitializer;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:dashboard-reservas-http;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.main.allow-bean-definition-overriding=true",
        "app.devoluciones.storage-dir=./target/test-storage/dashboard-reservas-http"
})
@ActiveProfiles("test")
@ContextConfiguration(initializers = JwtTestInitializer.class)
class ReservasDashboardControllerIntegrationTests {

    private static final String RESERVAS_POR_MES = "/api/admin/dashboard/reservas-por-mes";
    private static final String PENDIENTES_REVISION = "/api/admin/dashboard/reservas-pendientes-revision";

    // Reloj fijo al 15 de junio de 2026 (10:00 America/Lima).
    @TestConfiguration
    static class RelojFijoConfig {
        @Bean("clock")
        @Primary
        Clock clockFijo() {
            return Clock.fixed(
                    Instant.parse("2026-06-15T15:00:00Z"),
                    ZoneId.of("America/Lima")
            );
        }
    }

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbc;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        limpiarDatosPrueba();
        prepararDatosBase();
    }

    @AfterEach
    void tearDown() {
        limpiarDatosPrueba();
    }

    @Test
    void debeRequerirAutenticacionEnAmbosEndpoints() throws Exception {
        mockMvc.perform(get(RESERVAS_POR_MES + "?anio=2026"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get(PENDIENTES_REVISION))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {"CLIENTE", "EMPLEADO"})
    void debeDenegarAccesoARolesNoAutorizados(String rol) throws Exception {
        mockMvc.perform(get(RESERVAS_POR_MES + "?anio=2026")
                        .with(user("usuario").roles(rol)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get(PENDIENTES_REVISION)
                        .with(user("usuario").roles(rol)))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "?anio=abc",
            "?anio=2019",
            "?anio=2101"
    })
    @WithMockUser(roles = "ADMIN")
    void debeRechazarParametrosInvalidosOAusentesEnReservasPorMes(String query) throws Exception {
        mockMvc.perform(get(RESERVAS_POR_MES + query))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void debeContarReservasPorMesIncluyendoTodosLosEstadosYMesesFuturosEnNull() throws Exception {
        // Dos reservas en enero (una CONFIRMADA con 4 viajeros y una CANCELADA), una en junio.
        insertarReserva(-94001L, -94001L, 4, "800.00", "CONFIRMADA",
                LocalDateTime.of(2026, 1, 10, 11, 0), null, false, "APROBADO");
        insertarReserva(-94002L, -94001L, 1, "200.00", "CANCELADA",
                LocalDateTime.of(2026, 1, 20, 16, 0), null, false, "RECHAZADO");
        insertarReserva(-94003L, -94001L, 2, "400.00", "VENCIDA",
                LocalDateTime.of(2026, 6, 5, 9, 0), null, false, "RECHAZADO");

        mockMvc.perform(get(RESERVAS_POR_MES + "?anio=2026"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.anio").value(2026))
                .andExpect(jsonPath("$.consultadoEn", endsWith("-05:00")))
                .andExpect(jsonPath("$.meses", hasSize(12)))
                .andExpect(jsonPath("$.meses[0].mes").value(1))
                .andExpect(jsonPath("$.meses[0].cantidadReservas").value(2))
                .andExpect(jsonPath("$.meses[1].cantidadReservas").value(0))
                .andExpect(jsonPath("$.meses[5].cantidadReservas").value(1))
                .andExpect(jsonPath("$.meses[6].cantidadReservas").value(nullValue()))
                .andExpect(jsonPath("$.meses[11].cantidadReservas").value(nullValue()));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void debeListarPendientesRevisionOrdenadasSinExponerDatosSensibles() throws Exception {
        // Elegible 1 (más antigua, mes anterior): OBSERVADA + retención manual -> RESOLUCION_MANUAL
        insertarReserva(-94010L, -94001L, 1, "520.00", "OBSERVADA",
                LocalDateTime.of(2026, 5, 28, 9, 15),
                LocalDateTime.of(2026, 5, 29, 9, 15), true, "RECHAZADO");

        // Elegible 2: PENDIENTE + pago EN_REVISION -> COMPROBANTE
        insertarReserva(-94011L, -94001L, 2, "1600.00", "PENDIENTE",
                LocalDateTime.of(2026, 6, 10, 14, 30),
                null, false, "EN_REVISION");

        // Excluida: OBSERVADA con plazo ordinario vencido antes de la salida y sin retención
        insertarReserva(-94012L, -94001L, 1, "300.00", "OBSERVADA",
                LocalDateTime.of(2026, 6, 12, 10, 0),
                LocalDateTime.of(2026, 6, 13, 10, 0), false, "RECHAZADO");

        mockMvc.perform(get(PENDIENTES_REVISION))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.consultadoEn", endsWith("-05:00")))
                .andExpect(jsonPath("$.reservas", hasSize(2)))
                .andExpect(jsonPath("$.reservas[*].id", contains(-94010, -94011)))
                .andExpect(jsonPath("$.reservas[0].cliente").value("Ana Torres"))
                .andExpect(jsonPath("$.reservas[0].paquete").value("Machu Picchu Clásico"))
                .andExpect(jsonPath("$.reservas[0].tipoRevision").value("RESOLUCION_MANUAL"))
                .andExpect(jsonPath("$.reservas[1].tipoRevision").value("COMPROBANTE"))
                .andExpect(jsonPath("$.reservas[0].email").doesNotExist())
                .andExpect(jsonPath("$.reservas[0].referenciaOperacion").doesNotExist());
    }

    private void prepararDatosBase() {
        jdbc.update("""
                INSERT INTO usuarios(id, nombre, apellido, usuario, celular, email, password_hash, estado, rol_id)
                VALUES(-94001, 'Ana', 'Torres', 'dashboard_res_qa', '999888777', 'ana.res@example.test',
                       'hash', 'ACTIVO', (SELECT id FROM roles WHERE nombre = 'CLIENTE'))
                """);
        jdbc.update("""
                INSERT INTO destinos(id_destino, nombre, ubicacion, subtitulo, descripcion, estado)
                VALUES(-94001, 'Cusco', 'Cusco, Perú', 'Prueba', 'Prueba', TRUE)
                """);
        jdbc.update("""
                INSERT INTO paquetes(id, destino_id, nombre, descripcion, precio, duracion_dias,
                                     imagen_principal, estado, fecha_creacion)
                VALUES(-94001, -94001, 'Machu Picchu Clásico', 'Prueba', 800.00, 3,
                       'test.png', 'PUBLICADO', '2026-01-01 00:00:00')
                """);
        jdbc.update("""
                INSERT INTO salidas_programadas(id, paquete_id, fecha_salida, cupos_totales, estado)
                VALUES(-94001, -94001, ?, 30, 'DISPONIBLE')
                """, LocalDate.of(2026, 7, 15));
    }

    private void insertarReserva(
            Long id,
            Long salidaId,
            int personas,
            String total,
            String estadoReserva,
            LocalDateTime fechaReserva,
            LocalDateTime vencimiento,
            boolean requiereRevisionManual,
            String estadoPago) {

        jdbc.update("""
                INSERT INTO reservas(id, cliente_id, salida_id, cantidad_personas, precio_unitario,
                                     precio_total, estado, fecha_reserva, fecha_vencimiento_correccion,
                                     reenvio_utilizado, requiere_revision_manual)
                VALUES(?, -94001, ?, ?, 400.00, ?, ?, ?, ?, FALSE, ?)
                """, id, salidaId, personas, total, estadoReserva, fechaReserva, vencimiento, requiereRevisionManual);

        jdbc.update("""
                INSERT INTO pagos(id, reserva_id, estado)
                VALUES(?, ?, ?)
                """, id, id, estadoPago);
    }

    private void limpiarDatosPrueba() {
        jdbc.update("DELETE FROM pagos WHERE id <= -94000");
        jdbc.update("DELETE FROM reservas WHERE id <= -94000");
        jdbc.update("DELETE FROM salidas_programadas WHERE id <= -94000");
        jdbc.update("DELETE FROM paquetes WHERE id <= -94000");
        jdbc.update("DELETE FROM destinos WHERE id_destino <= -94000");
        jdbc.update("DELETE FROM usuarios WHERE id <= -94000");
    }
}