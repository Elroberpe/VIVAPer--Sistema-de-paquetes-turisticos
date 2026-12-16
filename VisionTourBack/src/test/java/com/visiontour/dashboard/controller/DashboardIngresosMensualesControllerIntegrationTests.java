package com.visiontour.dashboard.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.visiontour.support.JwtTestInitializer;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:dashboard-ingresos-mes-http;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.main.allow-bean-definition-overriding=true",
        "app.devoluciones.storage-dir=./target/test-storage/dashboard-ingresos-mes-http"
})
@ActiveProfiles("test")
@ContextConfiguration(initializers = JwtTestInitializer.class)
class DashboardIngresosMensualesControllerIntegrationTests {

    private static final String INGRESOS_POR_MES = "/api/admin/dashboard/ingresos-por-mes";
    private static final String INGRESOS_CONFIRMADOS = "/api/admin/dashboard/ingresos-confirmados";

    // Fijamos el reloj al 15 de junio de 2026 (10:00 America/Lima) para probar
    // de forma determinística año pasado (2025), año actual (2026) y año futuro (2027).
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

    private final ObjectMapper objectMapper = new ObjectMapper();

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
    void debeRequerirAutenticacion() throws Exception {
        mockMvc.perform(get(INGRESOS_POR_MES + "?anio=2026"))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {"CLIENTE", "EMPLEADO"})
    void debeDenegarAccesoARolesNoAutorizados(String rol) throws Exception {
        mockMvc.perform(get(INGRESOS_POR_MES + "?anio=2026")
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
    void debeRechazarParametrosInvalidosOAusentes(String query) throws Exception {
        mockMvc.perform(get(INGRESOS_POR_MES + query))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void debeRetornarDoceMesesNumericosParaAnioPasado() throws Exception {
        crearPagoConConfirmacion(-93001, "APROBADO", "450.50", LocalDateTime.of(2025, 2, 10, 11, 0));
        crearPagoConConfirmacion(-93002, "APROBADO", "1200.00", LocalDateTime.of(2025, 11, 20, 16, 0));

        mockMvc.perform(get(INGRESOS_POR_MES + "?anio=2025"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.anio").value(2025))
                .andExpect(jsonPath("$.moneda").value("PEN"))
                .andExpect(jsonPath("$.consultadoEn", endsWith("-05:00")))
                .andExpect(jsonPath("$.meses", hasSize(12)))
                .andExpect(jsonPath("$.meses[0].mes").value(1))
                .andExpect(jsonPath("$.meses[0].total").value(0.00))
                .andExpect(jsonPath("$.meses[1].mes").value(2))
                .andExpect(jsonPath("$.meses[1].total").value(450.50))
                .andExpect(jsonPath("$.meses[10].mes").value(11))
                .andExpect(jsonPath("$.meses[10].total").value(1200.00))
                .andExpect(jsonPath("$.meses[11].mes").value(12))
                .andExpect(jsonPath("$.meses[11].total").value(0.00));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void debeRetornarMesesFuturosEnNullParaAnioActualYExcluirNoAprobados() throws Exception {
        // Meses transcurridos o en curso de 2026 (reloj fijado en junio 2026).
        crearPagoConConfirmacion(-93001, "APROBADO", "500.00", LocalDateTime.of(2026, 1, 15, 9, 0));
        crearPagoConConfirmacion(-93002, "APROBADO", "300.00", LocalDateTime.of(2026, 1, 25, 14, 0));
        crearPagoConConfirmacion(-93003, "APROBADO", "950.00", LocalDateTime.of(2026, 6, 10, 18, 0));
        // Pagos no aprobados que no deben sumarse.
        crearPagoSinConfirmacion(-93004, "RECHAZADO", "700.00");
        crearPagoSinConfirmacion(-93005, "EN_REVISION", "600.00");

        mockMvc.perform(get(INGRESOS_POR_MES + "?anio=2026"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.anio").value(2026))
                .andExpect(jsonPath("$.moneda").value("PEN"))
                .andExpect(jsonPath("$.consultadoEn", endsWith("-05:00")))
                .andExpect(jsonPath("$.meses", hasSize(12)))
                .andExpect(jsonPath("$.meses[0].mes").value(1))
                .andExpect(jsonPath("$.meses[0].total").value(800.00))
                .andExpect(jsonPath("$.meses[1].mes").value(2))
                .andExpect(jsonPath("$.meses[1].total").value(0.00))
                .andExpect(jsonPath("$.meses[5].mes").value(6))
                .andExpect(jsonPath("$.meses[5].total").value(950.00))
                // Meses 7 a 12 son futuros respecto a junio 2026 -> null.
                .andExpect(jsonPath("$.meses[6].mes").value(7))
                .andExpect(jsonPath("$.meses[6].total").value(nullValue()))
                .andExpect(jsonPath("$.meses[11].mes").value(12))
                .andExpect(jsonPath("$.meses[11].total").value(nullValue()));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void debeRetornarTodosLosMesesEnNullParaAnioFuturo() throws Exception {
        mockMvc.perform(get(INGRESOS_POR_MES + "?anio=2027"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.anio").value(2027))
                .andExpect(jsonPath("$.moneda").value("PEN"))
                .andExpect(jsonPath("$.meses", hasSize(12)))
                .andExpect(jsonPath("$.meses[0].total").value(nullValue()))
                .andExpect(jsonPath("$.meses[5].total").value(nullValue()))
                .andExpect(jsonPath("$.meses[11].total").value(nullValue()));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void debeRetornarError500CuandoExisteConfirmacionInconsistente() throws Exception {
        // Pago aprobado sin registro CONFIRMACION en reserva_decisiones.
        crearPagoSinConfirmacion(-93001, "APROBADO", "500.00");

        mockMvc.perform(get(INGRESOS_POR_MES + "?anio=2026"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.meses").doesNotExist());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void debeCoincidirExactamenteConIngresosConfirmadosMesAMes() throws Exception {
        // Sembramos movimientos en varios meses de 2026, incluyendo una reserva
        // cancelada posteriormente y otra con múltiples comprobantes.
        crearPagoConConfirmacion(-93001, "APROBADO", "1250.50", LocalDateTime.of(2026, 1, 5, 10, 0));
        crearPagoConConfirmacion(-93002, "APROBADO", "349.50", LocalDateTime.of(2026, 1, 28, 22, 0));
        crearPagoConConfirmacion(-93003, "APROBADO", "800.00", LocalDateTime.of(2026, 3, 12, 14, 0));
        crearPagoConConfirmacion(-93004, "APROBADO", "620.00", LocalDateTime.of(2026, 6, 1, 8, 30));

        // Cancelamos la reserva -93003 luego de confirmada: el ingreso histórico se conserva.
        jdbc.update("UPDATE reservas SET estado = 'CANCELADA' WHERE id = ?", -93003L);
        jdbc.update("""
                INSERT INTO reserva_decisiones (reserva_id, accion, fecha)
                VALUES (?, 'CANCELACION', ?)
                """, -93003L, LocalDateTime.of(2026, 3, 20, 10, 0));

        // Agregamos un segundo comprobante al pago -93001 para confirmar que no duplica.
        jdbc.update("""
                INSERT INTO pago_comprobantes
                (pago_id, numero_version, metodo_pago, ruta_archivo, estado, fecha_envio, fecha_revision)
                VALUES (?, 2, 'YAPE', 'v2.png', 'APROBADO', '2026-01-05 09:00:00', '2026-01-05 10:00:00')
                """, -93001L);

        String serieJson = mockMvc.perform(get(INGRESOS_POR_MES + "?anio=2026"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode serieNode = objectMapper.readTree(serieJson);
        JsonNode mesesNode = serieNode.get("meses");

        // Comparamos los meses 1 a 6 contra el endpoint /ingresos-confirmados.
        for (int mes = 1; mes <= 6; mes++) {
            BigDecimal totalEnSerie = mesesNode.get(mes - 1).get("total").decimalValue();

            String kpiJson = mockMvc.perform(get(INGRESOS_CONFIRMADOS + "?anio=2026&mes=" + mes))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();

            BigDecimal totalEnKpi = objectMapper.readTree(kpiJson).get("total").decimalValue();

            assertThat(totalEnSerie)
                    .as("Coincidencia de ingresos en 2026-%02d", mes)
                    .isEqualByComparingTo(totalEnKpi);
        }
    }

    private void prepararDatosBase() {
        jdbc.update("""
                INSERT INTO usuarios
                (id, nombre, apellido, usuario, celular,
                 email, password_hash, estado, rol_id)
                VALUES
                (-93001, 'Cliente', 'Http', 'dashboard_mes_http',
                 '987654321', 'dashboard.mes.http@example.com',
                 'hash-prueba', 'ACTIVO',
                 (SELECT id FROM roles WHERE nombre = 'CLIENTE'))
                """);

        jdbc.update("""
                INSERT INTO destinos
                (id_destino, nombre, ubicacion, subtitulo,
                 descripcion, estado)
                VALUES
                (-93001, 'Destino Http QA', 'Cusco', 'Prueba',
                 'Destino de pruebas http', TRUE)
                """);

        jdbc.update("""
                INSERT INTO paquetes
                (id, destino_id, nombre, descripcion, precio,
                 duracion_dias, imagen_principal, estado,
                 fecha_creacion)
                VALUES
                (-93001, -93001, 'Paquete Http QA', 'Prueba',
                 100.00, 2, 'prueba.png', 'PUBLICADO',
                 '2025-01-01 00:00:00')
                """);

        jdbc.update("""
                INSERT INTO salidas_programadas
                (id, paquete_id, fecha_salida, cupos_totales, estado)
                VALUES
                (-93001, -93001, '2028-06-01', 20, 'DISPONIBLE')
                """);
    }

    private void limpiarDatosPrueba() {
        jdbc.update("DELETE FROM reserva_decisiones WHERE reserva_id <= -93000");
        jdbc.update("DELETE FROM pago_comprobantes WHERE pago_id <= -93000");
        jdbc.update("DELETE FROM pago_devoluciones WHERE pago_id <= -93000");
        jdbc.update("DELETE FROM pagos WHERE id <= -93000");
        jdbc.update("DELETE FROM reservas WHERE id <= -93000");
        jdbc.update("DELETE FROM salidas_programadas WHERE id <= -93000");
        jdbc.update("DELETE FROM paquetes WHERE id <= -93000");
        jdbc.update("DELETE FROM destinos WHERE id_destino <= -93000");
        jdbc.update("DELETE FROM usuarios WHERE id <= -93000");
    }

    private void crearPagoConConfirmacion(
            long id,
            String estado,
            String monto,
            LocalDateTime fechaConfirmacion) {

        crearPagoSinConfirmacion(id, estado, monto);

        jdbc.update("""
                INSERT INTO reserva_decisiones (reserva_id, accion, fecha)
                VALUES (?, 'CONFIRMACION', ?)
                """, id, fechaConfirmacion);
    }

    private void crearPagoSinConfirmacion(
            long id,
            String estado,
            String monto) {

        String estadoReserva = estado.equals("APROBADO") ? "CONFIRMADA" : "CANCELADA";
        BigDecimal valor = new BigDecimal(monto);

        jdbc.update("""
                INSERT INTO reservas
                (id, cliente_id, salida_id, cantidad_personas,
                 precio_unitario, precio_total, estado, fecha_reserva)
                VALUES
                (?, -93001, -93001, 1, ?, ?, ?, '2025-01-01 00:00:00')
                """, id, valor, valor, estadoReserva);

        jdbc.update("""
                INSERT INTO pagos (id, reserva_id, estado)
                VALUES (?, ?, ?)
                """, id, id, estado);

        jdbc.update("""
                INSERT INTO pago_comprobantes
                (pago_id, numero_version, metodo_pago, ruta_archivo, estado, fecha_envio, fecha_revision)
                VALUES (?, 1, 'YAPE', 'v1.png', ?, '2025-01-01 00:00:00', '2025-01-01 01:00:00')
                """, id, estado);
    }
}
