package com.visiontour.dashboard.repository;

import com.visiontour.dashboard.repository.DashboardIngresosMensualesRepository.IngresoMesProyeccion;
import com.visiontour.pago.entity.Pago;
import com.visiontour.pago.entity.PagoComprobante;
import com.visiontour.pago.enums.EstadoComprobante;
import com.visiontour.pago.enums.MetodoPago;
import com.visiontour.reserva.entity.Reserva;
import com.visiontour.reserva.entity.ReservaDecision;
import com.visiontour.reserva.enums.AccionReserva;
import com.visiontour.support.JwtTestInitializer;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=${DASHBOARD_TEST_DB_URL:jdbc:h2:mem:dashboard-ingresos-mes-test;MODE=MySQL;DB_CLOSE_DELAY=-1}",
        "spring.datasource.username=${DASHBOARD_TEST_DB_USER:sa}",
        "spring.datasource.password=${DASHBOARD_TEST_DB_PASSWORD:}",
        "spring.datasource.driver-class-name=${DASHBOARD_TEST_DB_DRIVER:org.h2.Driver}",
        "app.devoluciones.storage-dir=./target/test-storage/dashboard-ingresos-mes"
})
@ActiveProfiles("test")
@ContextConfiguration(initializers = JwtTestInitializer.class)
@Transactional
class DashboardIngresosMensualesRepositoryTests {

    @Autowired
    private DashboardIngresosMensualesRepository repository;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager entityManager;

    private final LocalDateTime desde2026 = LocalDateTime.of(2026, 1, 1, 0, 0);
    private final LocalDateTime hasta2026 = LocalDateTime.of(2027, 1, 1, 0, 0);

    @BeforeEach
    void prepararDatos() {
        jdbc.update("""
                INSERT INTO usuarios
                (id, nombre, apellido, usuario, celular,
                 email, password_hash, estado, rol_id)
                VALUES
                (-92001, 'Cliente', 'Prueba', 'dashboard_mes_qa',
                 '987654321', 'dashboard.mes@example.com',
                 'hash-prueba', 'ACTIVO',
                 (SELECT id FROM roles WHERE nombre = 'CLIENTE'))
                """);

        jdbc.update("""
                INSERT INTO destinos
                (id_destino, nombre, ubicacion, subtitulo,
                 descripcion, estado)
                VALUES
                (-92001, 'Destino Mes QA', 'Cusco', 'Prueba',
                 'Destino de pruebas mensuales', TRUE)
                """);

        jdbc.update("""
                INSERT INTO paquetes
                (id, destino_id, nombre, descripcion, precio,
                 duracion_dias, imagen_principal, estado,
                 fecha_creacion)
                VALUES
                (-92001, -92001, 'Paquete Mes QA', 'Prueba',
                 100.00, 2, 'prueba.png', 'PUBLICADO',
                 '2025-11-01 00:00:00')
                """);

        jdbc.update("""
                INSERT INTO salidas_programadas
                (id, paquete_id, fecha_salida, cupos_totales, estado)
                VALUES
                (-92001, -92001, '2028-06-01', 20, 'DISPONIBLE')
                """);
    }

    @Test
    void debeRetornarVacioCuandoNoExistenMovimientos() {
        assertThat(repository.sumarIngresosPorMes(desde2026, hasta2026)).isEmpty();
        assertThat(repository.contarPagosAprobadosConConfirmacionInconsistente()).isZero();
    }

    @Test
    void debeAgruparSoloPagosAprobadosPorMesDeConfirmacion() {
        // Dos pagos aprobados en enero y uno en marzo.
        crearPago(-92001, "APROBADO", 500, LocalDateTime.of(2026, 1, 10, 12, 0));
        crearPago(-92002, "APROBADO", 300, LocalDateTime.of(2026, 1, 20, 18, 0));
        crearPago(-92003, "APROBADO", 750, LocalDateTime.of(2026, 3, 5, 9, 0));
        // Pagos no aprobados que deben excluirse.
        crearPago(-92004, "RECHAZADO", 400, LocalDateTime.of(2026, 1, 15, 10, 0));
        crearPago(-92005, "EN_REVISION", 600, LocalDateTime.of(2026, 2, 10, 10, 0));

        registrarDecision(-92001, AccionReserva.CONFIRMACION, LocalDateTime.of(2026, 1, 10, 12, 0));
        registrarDecision(-92002, AccionReserva.CONFIRMACION, LocalDateTime.of(2026, 1, 20, 18, 0));
        registrarDecision(-92003, AccionReserva.CONFIRMACION, LocalDateTime.of(2026, 3, 5, 9, 0));

        List<IngresoMesProyeccion> resultado = repository.sumarIngresosPorMes(desde2026, hasta2026);

        assertThat(resultado).hasSize(2);
        assertThat(resultado.get(0).getMes()).isEqualTo(1);
        assertThat(resultado.get(0).getTotal()).isEqualByComparingTo("800.00");
        assertThat(resultado.get(1).getMes()).isEqualTo(3);
        assertThat(resultado.get(1).getTotal()).isEqualByComparingTo("750.00");
    }

    @Test
    void noDebeDuplicarMontoConMultiplesComprobantesYDecisionesPrevias() {
        crearPago(-92001, "APROBADO", 800, LocalDateTime.of(2026, 1, 31, 23, 0));

        // Rechazamos el primer comprobante y agregamos un segundo comprobante aprobado.
        jdbc.update("""
                UPDATE pago_comprobantes
                SET estado = 'RECHAZADO'
                WHERE pago_id = ? AND numero_version = 1
                """, -92001L);

        PagoComprobante segundo = new PagoComprobante();
        segundo.setPago(entityManager.getReference(Pago.class, -92001L));
        segundo.setNumeroVersion(2);
        segundo.setMetodoPago(MetodoPago.YAPE);
        segundo.setRutaArchivo("segundo.png");
        segundo.setEstado(EstadoComprobante.APROBADO);
        segundo.setFechaEnvio(LocalDateTime.of(2026, 1, 31, 23, 30));
        segundo.setFechaRevision(LocalDateTime.of(2026, 1, 31, 23, 45));
        entityManager.persist(segundo);
        entityManager.flush();

        // Decisiones previas (RETENCION) y posterior (CANCELACION); la efectiva es CONFIRMACION en febrero.
        registrarDecision(-92001, AccionReserva.RETENCION, LocalDateTime.of(2026, 1, 31, 23, 0));
        registrarDecision(-92001, AccionReserva.CONFIRMACION, LocalDateTime.of(2026, 2, 2, 10, 0));
        registrarDecision(-92001, AccionReserva.CANCELACION, LocalDateTime.of(2026, 2, 15, 10, 0));

        List<IngresoMesProyeccion> resultado = repository.sumarIngresosPorMes(desde2026, hasta2026);

        assertThat(resultado).hasSize(1);
        assertThat(resultado.get(0).getMes()).isEqualTo(2);
        assertThat(resultado.get(0).getTotal()).isEqualByComparingTo("800.00");
    }

    @Test
    void debeRespetarLimitesDeCambioDeAnioYFebreroBisiesto() {
        // Cambio de año 2025 -> 2026 -> 2027.
        crearPago(-92001, "APROBADO", 100, LocalDateTime.of(2025, 12, 31, 23, 59, 59));
        crearPago(-92002, "APROBADO", 200, LocalDateTime.of(2026, 1, 1, 0, 0, 0));
        crearPago(-92003, "APROBADO", 300, LocalDateTime.of(2026, 12, 31, 23, 59, 59));
        crearPago(-92004, "APROBADO", 400, LocalDateTime.of(2027, 1, 1, 0, 0, 0));

        registrarDecision(-92001, AccionReserva.CONFIRMACION, LocalDateTime.of(2025, 12, 31, 23, 59, 59));
        registrarDecision(-92002, AccionReserva.CONFIRMACION, LocalDateTime.of(2026, 1, 1, 0, 0, 0));
        registrarDecision(-92003, AccionReserva.CONFIRMACION, LocalDateTime.of(2026, 12, 31, 23, 59, 59));
        registrarDecision(-92004, AccionReserva.CONFIRMACION, LocalDateTime.of(2027, 1, 1, 0, 0, 0));

        List<IngresoMesProyeccion> resultado2026 = repository.sumarIngresosPorMes(desde2026, hasta2026);

        assertThat(resultado2026).hasSize(2);
        assertThat(resultado2026.get(0).getMes()).isEqualTo(1);
        assertThat(resultado2026.get(0).getTotal()).isEqualByComparingTo("200.00");
        assertThat(resultado2026.get(1).getMes()).isEqualTo(12);
        assertThat(resultado2026.get(1).getTotal()).isEqualByComparingTo("300.00");

        // Febrero bisiesto en 2028 (29 de febrero vs 1 de marzo).
        crearPago(-92005, "APROBADO", 150, LocalDateTime.of(2028, 2, 29, 23, 59, 59));
        crearPago(-92006, "APROBADO", 250, LocalDateTime.of(2028, 3, 1, 0, 0, 0));

        registrarDecision(-92005, AccionReserva.CONFIRMACION, LocalDateTime.of(2028, 2, 29, 23, 59, 59));
        registrarDecision(-92006, AccionReserva.CONFIRMACION, LocalDateTime.of(2028, 3, 1, 0, 0, 0));

        List<IngresoMesProyeccion> resultado2028 = repository.sumarIngresosPorMes(
                LocalDateTime.of(2028, 1, 1, 0, 0),
                LocalDateTime.of(2029, 1, 1, 0, 0));

        assertThat(resultado2028).hasSize(2);
        assertThat(resultado2028.get(0).getMes()).isEqualTo(2);
        assertThat(resultado2028.get(0).getTotal()).isEqualByComparingTo("150.00");
        assertThat(resultado2028.get(1).getMes()).isEqualTo(3);
        assertThat(resultado2028.get(1).getTotal()).isEqualByComparingTo("250.00");
    }

    @Test
    void debeDetectarConfirmacionesAusentesYDuplicadas() {
        crearPago(-92001, "APROBADO", 200, LocalDateTime.of(2026, 2, 1, 10, 0));
        crearPago(-92002, "APROBADO", 300, LocalDateTime.of(2026, 2, 2, 10, 0));
        crearPago(-92003, "APROBADO", 400, LocalDateTime.of(2026, 2, 3, 10, 0));

        // -92001 sin CONFIRMACION, -92002 con 2 CONFIRMACION, -92003 consistente.
        registrarDecision(-92002, AccionReserva.CONFIRMACION, LocalDateTime.of(2026, 2, 2, 10, 0));
        registrarDecision(-92002, AccionReserva.CONFIRMACION, LocalDateTime.of(2026, 2, 2, 12, 0));
        registrarDecision(-92003, AccionReserva.CONFIRMACION, LocalDateTime.of(2026, 2, 3, 10, 0));

        assertThat(repository.contarPagosAprobadosConConfirmacionInconsistente())
                .isEqualTo(2L);
    }

    private void crearPago(
            long id,
            String estado,
            int monto,
            LocalDateTime fechaRevision) {

        String estadoReserva = estado.equals("APROBADO") ? "CONFIRMADA" : "CANCELADA";

        jdbc.update("""
                INSERT INTO reservas
                (id, cliente_id, salida_id, cantidad_personas,
                 precio_unitario, precio_total, estado, fecha_reserva)
                VALUES
                (?, -92001, -92001, 1, ?, ?, ?, '2025-11-01 00:00:00')
                """, id, monto, monto, estadoReserva);

        jdbc.update("""
                INSERT INTO pagos (id, reserva_id, estado)
                VALUES (?, ?, ?)
                """, id, id, estado);

        PagoComprobante comprobante = new PagoComprobante();
        comprobante.setPago(entityManager.getReference(Pago.class, id));
        comprobante.setNumeroVersion(1);
        comprobante.setMetodoPago(MetodoPago.YAPE);
        comprobante.setRutaArchivo("prueba.png");
        comprobante.setEstado(EstadoComprobante.valueOf(estado));
        comprobante.setFechaEnvio(LocalDateTime.of(2025, 11, 1, 0, 0));
        comprobante.setFechaRevision(fechaRevision);

        entityManager.persist(comprobante);
        entityManager.flush();
    }

    private void registrarDecision(
            long reservaId,
            AccionReserva accion,
            LocalDateTime fecha) {

        ReservaDecision decision = new ReservaDecision();
        decision.setReserva(entityManager.getReference(Reserva.class, reservaId));
        decision.setAccion(accion);
        decision.setFecha(fecha);

        entityManager.persist(decision);
        entityManager.flush();
    }
}
