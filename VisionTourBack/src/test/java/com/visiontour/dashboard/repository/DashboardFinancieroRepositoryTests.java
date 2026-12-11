package com.visiontour.dashboard.repository;

import com.visiontour.support.JwtTestInitializer;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Transactional;
import com.visiontour.pago.entity.Pago;
import com.visiontour.pago.entity.PagoComprobante;
import com.visiontour.pago.enums.EstadoComprobante;
import com.visiontour.pago.enums.MetodoPago;
import com.visiontour.devolucion.entity.PagoDevolucion;
import com.visiontour.devolucion.enums.EstadoDevolucion;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=${DASHBOARD_TEST_DB_URL:jdbc:h2:mem:dashboard-test;MODE=MySQL;DB_CLOSE_DELAY=-1}",
        "spring.datasource.username=${DASHBOARD_TEST_DB_USER:sa}",
        "spring.datasource.password=${DASHBOARD_TEST_DB_PASSWORD:}",
        "spring.datasource.driver-class-name=${DASHBOARD_TEST_DB_DRIVER:org.h2.Driver}",
        "app.devoluciones.storage-dir=./target/test-storage/dashboard-devoluciones"
})
@ActiveProfiles("test")
@ContextConfiguration(initializers = JwtTestInitializer.class)
@Transactional
class DashboardFinancieroRepositoryTests {

    @Autowired
    private DashboardFinancieroRepository repository;

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;

    private final LocalDateTime desde =
            LocalDateTime.of(2026, 12, 1, 0, 0);

    private final LocalDateTime hasta =
            LocalDateTime.of(2027, 1, 1, 0, 0);

    @BeforeEach
    void prepararDatos() {

        jdbc.update("""
                INSERT INTO usuarios
                (id, nombre, apellido, usuario, celular,
                 email, password_hash, estado, rol_id)
                VALUES
                (-90001, 'Cliente', 'Prueba', 'dashboard_qa',
                 '987654321', 'dashboard@example.com',
                 'hash-prueba', 'ACTIVO',
                 (SELECT id FROM roles WHERE nombre = 'CLIENTE'))
                """);

        jdbc.update("""
                INSERT INTO destinos
                (id_destino, nombre, ubicacion, subtitulo,
                 descripcion, estado)
                VALUES
                (-90001, 'Destino QA', 'Cusco', 'Prueba',
                 'Destino de pruebas', TRUE)
                """);

        jdbc.update("""
                INSERT INTO paquetes
                (id, destino_id, nombre, descripcion, precio,
                 duracion_dias, imagen_principal, estado,
                 fecha_creacion)
                VALUES
                (-90001, -90001, 'Paquete QA', 'Prueba',
                 100.00, 2, 'prueba.png', 'PUBLICADO',
                 '2026-11-01 00:00:00')
                """);

        jdbc.update("""
                INSERT INTO salidas_programadas
                (id, paquete_id, fecha_salida, cupos_totales, estado)
                VALUES
                (-90001, -90001, '2027-02-01', 20, 'DISPONIBLE')
                """);
    }

    @Test
    void debeRetornarCeroCuandoNoExistenMovimientos() {

        assertThat(repository.sumarIngresosAprobados(desde, hasta))
                .isZero();

        assertThat(repository.sumarIngresosRetenidos(desde, hasta))
                .isZero();

        assertThat(repository.sumarDevolucionesRealizadas(desde, hasta))
                .isZero();
    }

    @Test
    void debeSumarSoloIngresosAprobadosDentroDelPeriodo() {

        crearPago(-90001, "APROBADO", 500, desde);
        crearPago(-90002, "APROBADO", 300, hasta.minusSeconds(1));
        crearPago(-90003, "APROBADO", 200, hasta);
        crearPago(-90004, "APROBADO", 100, desde.minusSeconds(1));
        crearPago(-90005, "RECHAZADO", 400, desde.plusDays(5));

        assertThat(repository.sumarIngresosAprobados(desde, hasta))
                .isEqualByComparingTo("800.00");
    }

    @Test
    void debeSumarIngresosRetenidosConAbono() {

        crearPago(-90001, "RECHAZADO", 200, desde);
        crearPago(-90002, "RECHAZADO", 300, desde);
        crearPago(-90003, "RECHAZADO", 400, desde);
        crearPago(-90004, "APROBADO", 500, desde);

        crearDevolucion(-90001, "PENDIENTE", 200, desde, null);
        crearDevolucion(-90002, "COMPLETADA", 300, desde,
                desde.plusDays(1));
        crearDevolucion(-90004, "PENDIENTE", 100, desde, null);

        assertThat(repository.sumarIngresosRetenidos(desde, hasta))
                .isEqualByComparingTo("500.00");
    }

    @Test
    void debeSumarSoloDevolucionesCompletadasEnElPeriodo() {

        crearPago(-90001, "RECHAZADO", 200, desde);
        crearPago(-90002, "RECHAZADO", 300, desde);
        crearPago(-90003, "RECHAZADO", 400, desde);
        crearPago(-90004, "RECHAZADO", 500, desde);

        crearDevolucion(-90001, "PENDIENTE", 200, desde, null);

        crearDevolucion(-90002, "COMPLETADA", 300, desde,
                desde.plusDays(1));

        crearDevolucion(-90003, "COMPLETADA", 400, desde, hasta);

        crearDevolucion(-90004, "COMPLETADA", 500,
                desde.minusDays(2), desde);

        assertThat(repository.sumarDevolucionesRealizadas(desde, hasta))
                .isEqualByComparingTo("800.00");
    }

    private void crearPago(
            long id,
            String estado,
            int monto,
            LocalDateTime fechaRevision) {

        String estadoReserva = estado.equals("APROBADO")
                ? "CONFIRMADA" : "CANCELADA";

        jdbc.update("""
            INSERT INTO reservas
            (id, cliente_id, salida_id, cantidad_personas,
             precio_unitario, precio_total, estado, fecha_reserva)
            VALUES
            (?, -90001, -90001, 1, ?, ?, ?,
             '2026-11-01 00:00:00')
            """, id, monto, monto, estadoReserva);

        jdbc.update("""
            INSERT INTO pagos (id, reserva_id, estado)
            VALUES (?, ?, ?)
            """, id, id, estado);

        PagoComprobante comprobante = new PagoComprobante();

        comprobante.setPago(
                entityManager.getReference(Pago.class, id));

        comprobante.setNumeroVersion(1);
        comprobante.setMetodoPago(MetodoPago.YAPE);
        comprobante.setRutaArchivo("prueba.png");
        comprobante.setEstado(EstadoComprobante.valueOf(estado));
        comprobante.setFechaEnvio(
                LocalDateTime.of(2026, 11, 1, 0, 0));
        comprobante.setFechaRevision(fechaRevision);

        entityManager.persist(comprobante);
        entityManager.flush();
    }

    private void crearDevolucion(
            long pagoId,
            String estado,
            int monto,
            LocalDateTime fechaSolicitud,
            LocalDateTime fechaDevolucion) {

        PagoDevolucion devolucion = new PagoDevolucion();

        devolucion.setPago(
                entityManager.getReference(Pago.class, pagoId));

        devolucion.setEstado(
                EstadoDevolucion.valueOf(estado));

        devolucion.setMontoDevuelto(
                BigDecimal.valueOf(monto));

        devolucion.setFechaSolicitud(fechaSolicitud);
        devolucion.setFechaDevolucion(fechaDevolucion);

        entityManager.persist(devolucion);
        entityManager.flush();
    }
}