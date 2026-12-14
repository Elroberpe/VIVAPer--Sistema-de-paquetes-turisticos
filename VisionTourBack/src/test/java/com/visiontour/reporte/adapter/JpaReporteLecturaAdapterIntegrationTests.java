package com.visiontour.reporte.adapter;

import com.visiontour.devolucion.enums.EstadoDevolucion;
import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.reporte.dto.ReporteDestinosResponse;
import com.visiontour.reporte.dto.ReporteDevolucionesResponse;
import com.visiontour.reporte.dto.ReporteIngresosResponse;
import com.visiontour.reporte.dto.ReportePagosResponse;
import com.visiontour.reporte.dto.ReportePaquetesResponse;
import com.visiontour.reporte.dto.ReporteReservasResponse;
import com.visiontour.reporte.service.ReporteService;
import com.visiontour.support.JwtTestInitializer;
import com.visiontour.usuario.entity.Usuario;
import com.visiontour.usuario.enums.EstadoUsuario;
import com.visiontour.usuario.enums.RolNombre;
import com.visiontour.usuario.repository.RolRepository;
import com.visiontour.usuario.repository.UsuarioRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pruebas de integración reales contra BD (Flyway + H2) para las 6 consultas SQL de JpaReporteLecturaAdapter.
 */
@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = JwtTestInitializer.class)
@Transactional
class JpaReporteLecturaAdapterIntegrationTests {

    @Autowired ReporteService reporteService;
    @Autowired EntityManager entityManager;
    @Autowired JdbcTemplate jdbc;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired RolRepository rolRepository;

    @Test
    void ejecutaLasSeisConsultasConCorteDeMesVersionesDePagoYConciliacionSinDobleConteo() {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        Usuario cliente = usuarioRepository.saveAndFlush(new Usuario(
                "Ana",
                "Torres",
                "ana." + sufijo + "@test.com",
                "9" + String.format("%08d", Math.abs(sufijo.hashCode()) % 100_000_000),
                "u" + sufijo,
                "$2a$10$hashDePruebaNoUsadoParaLoginReal1234567890123456789012",
                EstadoUsuario.ACTIVO,
                rolRepository.findByNombre(RolNombre.CLIENTE).orElseThrow()
        ));

        // Destino, paquete publicado y salida programada.
        jdbc.update("""
                INSERT INTO destinos(nombre, ubicacion, subtitulo, descripcion, estado)
                VALUES (?, ?, 'Sub', 'Desc', TRUE)
                """, "Cusco-" + sufijo, "Cusco, Perú");
        Long destinoId = jdbc.queryForObject(
                "SELECT id_destino FROM destinos WHERE nombre = ?", Long.class, "Cusco-" + sufijo);

        jdbc.update("""
                INSERT INTO paquetes(destino_id, nombre, subtitulo, descripcion, precio, duracion_dias, imagen_principal, estado, fecha_creacion)
                VALUES (?, ?, 'Sub', 'Desc', 500.00, 3, 'foto.jpg', 'PUBLICADO', TIMESTAMP '2026-12-01 09:00:00')
                """, destinoId, "Paquete-" + sufijo);
        Long paqueteId = jdbc.queryForObject(
                "SELECT id FROM paquetes WHERE nombre = ?", Long.class, "Paquete-" + sufijo);

        jdbc.update("""
                INSERT INTO salidas_programadas(paquete_id, fecha_salida, cupos_totales, estado)
                VALUES (?, ?, 20, 'DISPONIBLE')
                """, paqueteId, LocalDate.of(2027, 2, 10));
        Long salidaId = jdbc.queryForObject(
                "SELECT id FROM salidas_programadas WHERE paquete_id = ?", Long.class, paqueteId);

        // 1) Reserva en el límite exacto de diciembre (31/12 23:59:59): CONFIRMADA por S/ 1000.00
        //    con pago APROBADO en versión 2 (v1 rechazada + v2 aprobada) y devolución parcial COMPLETADA de S/ 700.00.
        LocalDateTime finDiciembre = LocalDateTime.of(2026, 12, 31, 23, 59, 59);
        exec("""
                INSERT INTO reservas(cliente_id, salida_id, cantidad_personas, precio_unitario, precio_total, estado, fecha_reserva)
                VALUES (?1, ?2, 2, 500.00, 1000.00, 'CONFIRMADA', ?3)
                """, cliente.getId(), salidaId, finDiciembre);
        Long reservaDic1 = jdbc.queryForObject("SELECT MAX(id) FROM reservas", Long.class);

        jdbc.update("""
                INSERT INTO pagos(reserva_id, estado, cuenta_receptora, referencia_operacion)
                VALUES (?, 'APROBADO', 'BCP_01', ?)
                """, reservaDic1, "REF-AP-" + sufijo);
        Long pagoDic1 = jdbc.queryForObject("SELECT MAX(id) FROM pagos", Long.class);

        exec("""
                INSERT INTO pago_comprobantes(pago_id, numero_version, metodo_pago, ruta_archivo, estado, fecha_envio, fecha_revision, motivo_rechazo)
                VALUES (?1, 1, 'YAPE', 'v1.jpg', 'RECHAZADO', ?2, ?3, 'Borroso')
                """, pagoDic1, LocalDateTime.of(2026, 12, 30, 10, 0), LocalDateTime.of(2026, 12, 30, 12, 0));
        exec("""
                INSERT INTO pago_comprobantes(pago_id, numero_version, metodo_pago, ruta_archivo, estado, fecha_envio, fecha_revision)
                VALUES (?1, 2, 'YAPE', 'v2.jpg', 'APROBADO', ?2, ?3)
                """, pagoDic1, LocalDateTime.of(2026, 12, 31, 20, 0), finDiciembre);

        exec("""
                INSERT INTO pago_devoluciones(pago_id, estado, monto_devuelto, fecha_solicitud, metodo_devolucion, cuenta_origen, referencia_operacion, fecha_devolucion)
                VALUES (?1, 'COMPLETADA', 700.00, ?2, 'TRANSFERENCIA', 'BCP_01', ?3, ?4)
                """, pagoDic1, LocalDateTime.of(2026, 12, 31, 21, 0), "DEV-C-" + sufijo, finDiciembre);

        // 2) Reserva en diciembre CANCELADA (S/ 400.00) con pago RECHAZADO y devolución PENDIENTE de S/ 400.00.
        LocalDateTime mitadDiciembre = LocalDateTime.of(2026, 12, 15, 10, 0);
        exec("""
                INSERT INTO reservas(cliente_id, salida_id, cantidad_personas, precio_unitario, precio_total, estado, fecha_reserva)
                VALUES (?1, ?2, 1, 400.00, 400.00, 'CANCELADA', ?3)
                """, cliente.getId(), salidaId, mitadDiciembre);
        Long reservaDic2 = jdbc.queryForObject("SELECT MAX(id) FROM reservas", Long.class);

        jdbc.update("""
                INSERT INTO pagos(reserva_id, estado) VALUES (?, 'RECHAZADO')
                """, reservaDic2);
        Long pagoDic2 = jdbc.queryForObject("SELECT MAX(id) FROM pagos", Long.class);

        exec("""
                INSERT INTO pago_comprobantes(pago_id, numero_version, metodo_pago, ruta_archivo, estado, fecha_envio, fecha_revision, motivo_rechazo)
                VALUES (?1, 1, 'PLIN', 'r1.jpg', 'RECHAZADO', ?2, ?3, 'Monto incompleto')
                """, pagoDic2, mitadDiciembre, mitadDiciembre.plusHours(1));

        exec("""
                INSERT INTO pago_devoluciones(pago_id, estado, monto_devuelto, fecha_solicitud)
                VALUES (?1, 'PENDIENTE', 400.00, ?2)
                """, pagoDic2, mitadDiciembre.plusDays(1));

        // 3) Reserva en el primer segundo de enero 2027 (01/01 00:00:00): NO debe entrar en diciembre 2026.
        LocalDateTime inicioEnero = LocalDateTime.of(2027, 1, 1, 0, 0, 0);
        exec("""
                INSERT INTO reservas(cliente_id, salida_id, cantidad_personas, precio_unitario, precio_total, estado, fecha_reserva)
                VALUES (?1, ?2, 1, 500.00, 500.00, 'CONFIRMADA', ?3)
                """, cliente.getId(), salidaId, inicioEnero);
        Long reservaEne = jdbc.queryForObject("SELECT MAX(id) FROM reservas", Long.class);

        jdbc.update("""
                INSERT INTO pagos(reserva_id, estado, cuenta_receptora, referencia_operacion)
                VALUES (?, 'APROBADO', 'INTERBANK_01', ?)
                """, reservaEne, "REF-ENE-" + sufijo);
        Long pagoEne = jdbc.queryForObject("SELECT MAX(id) FROM pagos", Long.class);

        exec("""
                INSERT INTO pago_comprobantes(pago_id, numero_version, metodo_pago, ruta_archivo, estado, fecha_envio, fecha_revision)
                VALUES (?1, 1, 'TRANSFERENCIA', 'ene.jpg', 'APROBADO', ?2, ?3)
                """, pagoEne, inicioEnero, inicioEnero);

        // --- Verificación 1: INGRESOS diciembre (1000 bruto - 700 devolución = 300 neto, sin doble conteo) ---
        ReporteIngresosResponse ingresosDic = reporteService.obtenerReporteIngresos(2026, 12);
        assertThat(ingresosDic.filas()).hasSize(1);
        assertThat(ingresosDic.filas().get(0).fechaAprobacion()).isEqualTo(finDiciembre);
        assertThat(ingresosDic.resumen().cantidadCobros()).isEqualTo(1L);
        assertThat(ingresosDic.resumen().totalIngresosBrutos()).isEqualByComparingTo(new BigDecimal("1000.00"));
        assertThat(ingresosDic.resumen().totalEgresosDevoluciones()).isEqualByComparingTo(new BigDecimal("700.00"));
        assertThat(ingresosDic.resumen().ingresoNeto()).isEqualByComparingTo(new BigDecimal("300.00"));

        // Enero 2027 incluye solo la reserva del 01/01 00:00:00.
        ReporteIngresosResponse ingresosEne = reporteService.obtenerReporteIngresos(2027, 1);
        assertThat(ingresosEne.filas()).hasSize(1);
        assertThat(ingresosEne.resumen().ingresoNeto()).isEqualByComparingTo(new BigDecimal("500.00"));

        // --- Verificación 2: DEVOLUCIONES diciembre (separa COMPLETADA y PENDIENTE) ---
        ReporteDevolucionesResponse devDic = reporteService.obtenerReporteDevoluciones(2026, 12);
        assertThat(devDic.filas()).hasSize(2);
        assertThat(devDic.filas().get(0).estado()).isEqualTo(EstadoDevolucion.COMPLETADA);
        assertThat(devDic.resumen().totalDevueltoCompletadas()).isEqualByComparingTo(new BigDecimal("700.00"));
        assertThat(devDic.resumen().totalPendientePorTransferir()).isEqualByComparingTo(new BigDecimal("400.00"));

        // --- Verificación 3: PAGOS diciembre (pagoDic1 con v1+v2 aparece UNA sola vez, versión 2) ---
        ReportePagosResponse pagosDic = reporteService.obtenerReportePagos(2026, 12);
        assertThat(pagosDic.filas()).hasSize(2);
        assertThat(pagosDic.resumen().aprobados()).isEqualTo(1L);
        assertThat(pagosDic.resumen().rechazados()).isEqualTo(1L);
        assertThat(pagosDic.filas().stream()
                .filter(f -> f.pagoId().equals(pagoDic1))
                .findFirst().orElseThrow().numeroVersion()).isEqualTo(2);
        assertThat(pagosDic.filas().stream()
                .filter(f -> f.pagoId().equals(pagoDic1))
                .findFirst().orElseThrow().estadoPago()).isEqualTo(EstadoPago.APROBADO);

        // --- Verificación 4: RESERVAS diciembre ---
        ReporteReservasResponse reservasDic = reporteService.obtenerReporteReservas(2026, 12);
        assertThat(reservasDic.filas()).hasSize(2);
        assertThat(reservasDic.resumen().totalReservas()).isEqualTo(2L);
        assertThat(reservasDic.resumen().totalViajeros()).isEqualTo(3L);
        assertThat(reservasDic.resumen().montoConfirmado()).isEqualByComparingTo(new BigDecimal("1000.00"));

        // --- Verificación 5 y 6: PAQUETES y DESTINOS diciembre ---
        ReportePaquetesResponse paqDic = reporteService.obtenerReportePaquetes(2026, 12);
        assertThat(paqDic.filas()).hasSize(1);
        assertThat(paqDic.filas().get(0).reservasConfirmadas()).isEqualTo(1L);
        assertThat(paqDic.filas().get(0).canceladasOVencidas()).isEqualTo(1L);
        assertThat(paqDic.filas().get(0).ingresosGenerados()).isEqualByComparingTo(new BigDecimal("1000.00"));

        ReporteDestinosResponse destDic = reporteService.obtenerReporteDestinos(2026, 12);
        assertThat(destDic.filas()).hasSize(1);
        assertThat(destDic.filas().get(0).paquetesPublicados()).isEqualTo(1L);
        assertThat(destDic.filas().get(0).participacionPorcentaje()).isEqualByComparingTo(new BigDecimal("100.00"));
    }

    private void exec(String sql, Object... params) {
        var query = entityManager.createNativeQuery(sql);
        for (int i = 0; i < params.length; i++) {
            query.setParameter(i + 1, params[i]);
        }
        query.executeUpdate();
    }
}
