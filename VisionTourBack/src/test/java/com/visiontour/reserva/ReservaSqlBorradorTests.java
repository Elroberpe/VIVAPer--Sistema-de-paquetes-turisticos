package com.visiontour.reserva;

import com.visiontour.reserva.entity.Reserva;
import com.visiontour.reserva.enums.EstadoReserva;
import com.visiontour.reserva.service.ReservaReglasService;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verifica borradores en H2 con tablas padre mínimas SOLO de prueba.
 * No acredita migración conjunta, JPA, ni locks en MySQL.
 */
class ReservaSqlBorradorTests {
    private SingleConnectionDataSource datasource;
    private JdbcTemplate jdbc;
    private final LocalDate salida = LocalDate.of(2026, 12, 28);
    private final LocalDateTime ahora = LocalDateTime.of(2026, 12, 26, 10, 0);

    @BeforeEach
    void preparar() {
        datasource = new SingleConnectionDataSource("jdbc:h2:mem:reserva-" + UUID.randomUUID() + ";MODE=MySQL",
                "sa", "", true);
        jdbc = new JdbcTemplate(datasource);
        jdbc.execute("CREATE TABLE usuarios (id BIGINT PRIMARY KEY)");
        jdbc.execute("CREATE TABLE salidas_programadas (id BIGINT PRIMARY KEY)");
        jdbc.update("INSERT INTO usuarios VALUES (7), (3)");
        jdbc.update("INSERT INTO salidas_programadas VALUES (10), (11)");
        new ResourceDatabasePopulator(
                new ClassPathResource("db/pendientes/reservas.sql"),
                new ClassPathResource("db/pendientes/reserva_decisiones.sql"))
                .execute(datasource);
    }

    @AfterEach
    void cerrar() {
        if (datasource != null) datasource.destroy();
    }

    private void insertar(long id, long salidaId, int personas, String estado, LocalDateTime plazo, boolean retenida) {
        jdbc.update("""
                INSERT INTO reservas
                    (id,cliente_id,salida_id,cantidad_personas,precio_unitario,precio_total,estado,
                     fecha_reserva,fecha_vencimiento_correccion,requiere_revision_manual)
                VALUES (?,7,?,?,400.00,800.00,?,'2026-12-25 10:00:00',?,?)
                """, id, salidaId, personas, estado, plazo, retenida);
    }

    @Test
    void respetaOnceYSeisColumnasConDefaults() {
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_NAME='RESERVAS'
                """, Integer.class)).isEqualTo(11);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_NAME='RESERVA_DECISIONES'
                """, Integer.class)).isEqualTo(6);
        insertar(51, 10, 2, "PENDIENTE", null, false);
        assertThat(jdbc.queryForObject("SELECT reenvio_utilizado FROM reservas WHERE id=51", Boolean.class)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void rechazaPersonasInvalidas(int personas) {
        assertThatThrownBy(() -> insertar(51, 10, personas, "PENDIENTE", null, false))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void protegeEstadosPreciosClavesForaneasEHistorial() {
        assertThatThrownBy(() -> insertar(51, 10, 2, "OTRO", null, false))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertar(51, 999, 2, "PENDIENTE", null, false))
                .isInstanceOf(DataIntegrityViolationException.class);
        insertar(51, 10, 2, "PENDIENTE", null, false);
        assertThatThrownBy(() -> jdbc.update("UPDATE reservas SET precio_unitario=0 WHERE id=51"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE reservas SET precio_total=-1 WHERE id=51"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("DELETE FROM usuarios WHERE id=7"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("DELETE FROM salidas_programadas WHERE id=10"))
                .isInstanceOf(DataIntegrityViolationException.class);
        jdbc.update("""
                INSERT INTO reserva_decisiones (reserva_id,actor_id,accion,motivo,fecha)
                VALUES (51,NULL,'RETENCION','Inicio de salida',CURRENT_TIMESTAMP)
                """);
        assertThatThrownBy(() -> jdbc.update("DELETE FROM reservas WHERE id=51"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO reserva_decisiones (reserva_id,actor_id,accion,fecha)
                VALUES (51,NULL,'CONFIRMACION',CURRENT_TIMESTAMP)
                """)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @ParameterizedTest
    @CsvSource(value = {
            "PENDIENTE,NULL,false,true",
            "CONFIRMADA,NULL,false,true",
            "VENCIDA,NULL,false,false",
            "CANCELADA,NULL,false,false",
            "OBSERVADA,NULL,false,true",
            "OBSERVADA,2026-12-26T09:59:59,false,false",
            "OBSERVADA,2026-12-26T10:00:00,false,false",
            "OBSERVADA,2026-12-26T10:00:01,false,true",
            "OBSERVADA,2026-12-26T09:59:59,true,true",
            "OBSERVADA,2026-12-28T00:00:00,false,true",
            "OBSERVADA,2026-12-28T01:00:00,false,true"
    }, nullValues = "NULL")
    void consultaYReglasCompartenCriterioDeOcupacion(String estado, String fecha, boolean retenida, boolean ocupa)
            throws Exception {
        LocalDateTime plazo = fecha == null ? null : LocalDateTime.parse(fecha);
        insertar(51, 10, 2, estado, plazo, retenida);
        insertar(52, 11, 5, "CONFIRMADA", null, false); // Otra salida no debe sumarse.
        String sql = new ClassPathResource("db/pendientes/ocupacion_reservas.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        var params = Map.of("salidaId", 10L, "limiteSalida", salida.atStartOfDay(), "ahora", ahora);
        long total = new NamedParameterJdbcTemplate(jdbc).queryForObject(sql, params, Long.class);
        assertThat(total).isEqualTo(ocupa ? 2 : 0);
        Reserva r = new Reserva();
        r.setId(51L);
        r.setEstado(EstadoReserva.valueOf(estado));
        r.setFechaVencimientoCorreccion(plazo);
        r.setRequiereRevisionManual(retenida);
        assertThat(new ReservaReglasService().ocupaCupos(r, salida, ahora)).isEqualTo(ocupa);
    }

    @Test
    void igualdadConSalidaConservaCuposAunqueSchedulerNoCorra() throws Exception {
        insertar(51, 10, 2, "OBSERVADA", salida.atStartOfDay(), false);
        String sql = new ClassPathResource("db/pendientes/ocupacion_reservas.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        long total = new NamedParameterJdbcTemplate(jdbc).queryForObject(sql,
                Map.of("salidaId", 10L, "limiteSalida", salida.atStartOfDay(), "ahora", salida.plusDays(1).atStartOfDay()),
                Long.class);
        assertThat(total).isEqualTo(2);
    }
}
