package com.visiontour.dashboard.repository;

import com.visiontour.dashboard.dto.RankingPaqueteResponse;
import com.visiontour.support.JwtTestInitializer;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = JwtTestInitializer.class)
@Transactional
class DashboardPaquetesRepositoryTests {

    @Autowired
    private DashboardPaquetesRepository repository;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void debeSumarReservasDeDistintasSalidasDelMismoPaquete() {

        jdbc.update("""
                INSERT INTO usuarios(id, nombre, apellido, usuario, celular, email, password_hash, estado, rol_id)
                VALUES(9100, 'Cliente', 'Prueba', 'destinos-test', '999999999', 'destinos@example.test',
                       'hash', 'ACTIVO', (SELECT id FROM roles WHERE nombre = 'CLIENTE'))
                """);
        jdbc.update("""
                INSERT INTO destinos(id_destino, nombre, ubicacion, subtitulo, descripcion, estado)
                VALUES(9101, 'Cusco', 'Perú', 'Prueba', 'Prueba', TRUE)
                """);
        jdbc.update("""
                INSERT INTO paquetes(id, destino_id, nombre, descripcion, precio, duracion_dias,
                                     imagen_principal, estado, fecha_creacion)
                VALUES(9101, 9101, 'Tour Cusco', 'Prueba', 400, 2, 'test.png', 'PUBLICADO', CURRENT_TIMESTAMP)
                """);
        jdbc.update("""
                INSERT INTO salidas_programadas(id, paquete_id, fecha_salida, cupos_totales, estado)
                VALUES(9101, 9101, '2030-12-20', 100, 'DISPONIBLE'),
                      (9102, 9101, '2030-12-24', 100, 'DISPONIBLE')
                """);
        jdbc.update("""
                INSERT INTO reservas(cliente_id, salida_id, cantidad_personas, precio_unitario,
                                     precio_total, estado, fecha_reserva)
                VALUES(9100, 9101, 2, 400, 800, 'CONFIRMADA', '2026-12-15 12:00:00'),
                      (9100, 9102, 1, 400, 400, 'CONFIRMADA', '2026-12-15 12:00:00'),
                      (9100, 9102, 1, 400, 400, 'CANCELADA', '2026-12-15 12:00:00')
                """);

        List<RankingPaqueteResponse> resultado =
                repository.obtenerPaquetesMasSolicitados(
                        LocalDateTime.of(2026, 12, 1, 0, 0),
                        LocalDateTime.of(2027, 1, 1, 0, 0),
                        5);

        assertThat(resultado).containsExactly(new RankingPaqueteResponse(9101L, "Tour Cusco", 3L));
    }
}
