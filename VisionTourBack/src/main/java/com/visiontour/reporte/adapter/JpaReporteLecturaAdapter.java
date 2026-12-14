package com.visiontour.reporte.adapter;

import com.visiontour.reporte.dto.FilaDestinoReporte;
import com.visiontour.reporte.dto.FilaDevolucionReporte;
import com.visiontour.reporte.dto.FilaIngresoReporte;
import com.visiontour.reporte.dto.FilaPagoReporte;
import com.visiontour.reporte.dto.FilaPaqueteReporte;
import com.visiontour.reporte.dto.FilaReservaReporte;
import com.visiontour.reporte.port.ReporteLecturaPort;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.visiontour.devolucion.enums.EstadoDevolucion;
import com.visiontour.pago.enums.CuentaReceptora;
import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.pago.enums.MetodoPago;
import com.visiontour.paquete.enums.EstadoPaquete;
import com.visiontour.reserva.enums.EstadoReserva;

@Repository
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class JpaReporteLecturaAdapter implements ReporteLecturaPort {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public List<FilaIngresoReporte> listarIngresosAprobados(LocalDateTime inicio, LocalDateTime finExclusivo) {
        String sql = """
                SELECT pc.fecha_revision,
                       r.id,
                       CONCAT(u.nombre, ' ', u.apellido),
                       p.nombre,
                       sp.fecha_salida,
                       pc.metodo_pago,
                       pg.cuenta_receptora,
                       pg.referencia_operacion,
                       r.precio_total
                FROM pago_comprobantes pc
                JOIN pagos pg ON pg.id = pc.pago_id
                JOIN reservas r ON r.id = pg.reserva_id
                JOIN usuarios u ON u.id = r.cliente_id
                JOIN salidas_programadas sp ON sp.id = r.salida_id
                JOIN paquetes p ON p.id = sp.paquete_id
                WHERE pc.estado = 'APROBADO'
                  AND pc.fecha_revision >= :inicio
                  AND pc.fecha_revision < :finExclusivo
                ORDER BY pc.fecha_revision DESC, r.id DESC
                """;

        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery(sql)
                .setParameter("inicio", inicio)
                .setParameter("finExclusivo", finExclusivo)
                .getResultList();

        List<FilaIngresoReporte> resultado = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            resultado.add(new FilaIngresoReporte(
                    toLocalDateTime(row[0]),
                    toLong(row[1]),
                    (String) row[2],
                    (String) row[3],
                    toLocalDate(row[4]),
                    parseEnum(MetodoPago.class, row[5]),
                    parseEnum(CuentaReceptora.class, row[6]),
                    (String) row[7],
                    toBigDecimal(row[8])
            ));
        }
        return resultado;
    }

    @Override
    public BigDecimal sumarIngresosRetenidasConAbono(LocalDateTime inicio, LocalDateTime finExclusivo) {
        String sql = """
                SELECT COALESCE(SUM(r.precio_total - pd.monto_devuelto), 0)
                FROM pago_devoluciones pd
                JOIN pagos pg ON pg.id = pd.pago_id
                JOIN reservas r ON r.id = pg.reserva_id
                WHERE pd.estado = 'COMPLETADA'
                  AND pd.monto_devuelto < r.precio_total
                  AND pd.fecha_devolucion >= :inicio
                  AND pd.fecha_devolucion < :finExclusivo
                """;

        Object single = entityManager.createNativeQuery(sql)
                .setParameter("inicio", inicio)
                .setParameter("finExclusivo", finExclusivo)
                .getSingleResult();
        return toBigDecimal(single);
    }

    @Override
    public BigDecimal sumarEgresosDevolucionesCompletadas(LocalDateTime inicio, LocalDateTime finExclusivo) {
        String sql = """
                SELECT COALESCE(SUM(pd.monto_devuelto), 0)
                FROM pago_devoluciones pd
                WHERE pd.estado = 'COMPLETADA'
                  AND pd.fecha_devolucion >= :inicio
                  AND pd.fecha_devolucion < :finExclusivo
                """;

        Object single = entityManager.createNativeQuery(sql)
                .setParameter("inicio", inicio)
                .setParameter("finExclusivo", finExclusivo)
                .getSingleResult();
        return toBigDecimal(single);
    }

    @Override
    public List<FilaDevolucionReporte> listarDevoluciones(LocalDateTime inicio, LocalDateTime finExclusivo) {
        String sql = """
                SELECT pd.id,
                       pg.reserva_id,
                       CONCAT(u.nombre, ' ', u.apellido),
                       p.nombre,
                       pd.estado,
                       pd.fecha_solicitud,
                       pd.fecha_devolucion,
                       pd.metodo_devolucion,
                       pd.cuenta_origen,
                       pd.referencia_operacion,
                       pd.monto_devuelto
                FROM pago_devoluciones pd
                JOIN pagos pg ON pg.id = pd.pago_id
                JOIN reservas r ON r.id = pg.reserva_id
                JOIN usuarios u ON u.id = r.cliente_id
                JOIN salidas_programadas sp ON sp.id = r.salida_id
                JOIN paquetes p ON p.id = sp.paquete_id
                WHERE pd.estado IN ('PENDIENTE', 'COMPLETADA')
                  AND pd.fecha_solicitud >= :inicio
                  AND pd.fecha_solicitud < :finExclusivo
                ORDER BY pd.fecha_solicitud DESC, pd.id DESC
                """;

        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery(sql)
                .setParameter("inicio", inicio)
                .setParameter("finExclusivo", finExclusivo)
                .getResultList();

        List<FilaDevolucionReporte> resultado = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            resultado.add(new FilaDevolucionReporte(
                    toLong(row[0]),
                    toLong(row[1]),
                    (String) row[2],
                    (String) row[3],
                    parseEnum(EstadoDevolucion.class, row[4]),
                    toLocalDateTime(row[5]),
                    toLocalDateTime(row[6]),
                    parseEnum(MetodoPago.class, row[7]),
                    parseEnum(CuentaReceptora.class, row[8]),
                    (String) row[9],
                    toBigDecimal(row[10])
            ));
        }
        return resultado;
    }

    @Override
    public List<FilaReservaReporte> listarReservas(LocalDateTime inicio, LocalDateTime finExclusivo) {
        String sql = """
                SELECT r.id,
                       r.fecha_reserva,
                       CONCAT(u.nombre, ' ', u.apellido),
                       p.nombre,
                       d.nombre,
                       sp.fecha_salida,
                       r.cantidad_personas,
                       r.precio_total,
                       r.estado,
                       COALESCE(pg.estado, 'SIN_PAGO')
                FROM reservas r
                JOIN usuarios u ON u.id = r.cliente_id
                JOIN salidas_programadas sp ON sp.id = r.salida_id
                JOIN paquetes p ON p.id = sp.paquete_id
                JOIN destinos d ON d.id_destino = p.destino_id
                LEFT JOIN pagos pg ON pg.reserva_id = r.id
                WHERE r.fecha_reserva >= :inicio
                  AND r.fecha_reserva < :finExclusivo
                ORDER BY r.fecha_reserva DESC, r.id DESC
                """;

        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery(sql)
                .setParameter("inicio", inicio)
                .setParameter("finExclusivo", finExclusivo)
                .getResultList();

        List<FilaReservaReporte> resultado = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            EstadoPago estadoPago = row[9] != null && !"SIN_PAGO".equals(row[9].toString())
                    ? parseEnum(EstadoPago.class, row[9])
                    : null;

            resultado.add(new FilaReservaReporte(
                    toLong(row[0]),
                    toLocalDateTime(row[1]),
                    (String) row[2],
                    (String) row[3],
                    (String) row[4],
                    toLocalDate(row[5]),
                    toInt(row[6]),
                    toBigDecimal(row[7]),
                    parseEnum(EstadoReserva.class, row[8]),
                    estadoPago
            ));
        }
        return resultado;
    }

    @Override
    public List<FilaPagoReporte> listarPagos(LocalDateTime inicio, LocalDateTime finExclusivo) {
        String sql = """
                SELECT pg.id,
                       pg.reserva_id,
                       CONCAT(u.nombre, ' ', u.apellido),
                       p.nombre,
                       r.precio_total,
                       pc.metodo_pago,
                       pc.numero_version,
                       pc.estado,
                       pc.fecha_envio,
                       pc.fecha_revision,
                       pg.cuenta_receptora,
                       pg.referencia_operacion,
                       pc.motivo_rechazo
                FROM pago_comprobantes pc
                JOIN pagos pg ON pg.id = pc.pago_id
                JOIN reservas r ON r.id = pg.reserva_id
                JOIN usuarios u ON u.id = r.cliente_id
                JOIN salidas_programadas sp ON sp.id = r.salida_id
                JOIN paquetes p ON p.id = sp.paquete_id
                WHERE pc.fecha_envio >= :inicio
                  AND pc.fecha_envio < :finExclusivo
                  AND pc.numero_version = (
                      SELECT MAX(pc2.numero_version)
                      FROM pago_comprobantes pc2
                      WHERE pc2.pago_id = pc.pago_id
                  )
                ORDER BY pc.fecha_envio DESC, pg.id DESC
                """;

        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery(sql)
                .setParameter("inicio", inicio)
                .setParameter("finExclusivo", finExclusivo)
                .getResultList();

        List<FilaPagoReporte> resultado = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            resultado.add(new FilaPagoReporte(
                    toLong(row[0]),
                    toLong(row[1]),
                    (String) row[2],
                    (String) row[3],
                    toBigDecimal(row[4]),
                    parseEnum(MetodoPago.class, row[5]),
                    toInt(row[6]),
                    parseEnum(EstadoPago.class, row[7]),
                    toLocalDateTime(row[8]),
                    toLocalDateTime(row[9]),
                    parseEnum(CuentaReceptora.class, row[10]),
                    (String) row[11],
                    (String) row[12]
            ));
        }
        return resultado;
    }

    @Override
    public List<FilaPaqueteReporte> listarResumenPaquetes(LocalDateTime inicio, LocalDateTime finExclusivo) {
        String sql = """
                SELECT p.id,
                       p.nombre,
                       d.nombre,
                       p.estado,
                       p.precio,
                       COALESCE(SUM(CASE WHEN r.estado = 'CONFIRMADA' THEN 1 ELSE 0 END), 0),
                       COALESCE(SUM(CASE WHEN r.estado = 'CONFIRMADA' THEN r.cantidad_personas ELSE 0 END), 0),
                       COALESCE(SUM(CASE WHEN r.estado IN ('CANCELADA', 'VENCIDA') THEN 1 ELSE 0 END), 0),
                       COALESCE(SUM(CASE WHEN r.estado = 'CONFIRMADA' THEN r.precio_total ELSE 0 END), 0)
                FROM paquetes p
                JOIN destinos d ON d.id_destino = p.destino_id
                JOIN salidas_programadas sp ON sp.paquete_id = p.id
                JOIN reservas r ON r.salida_id = sp.id
                WHERE r.fecha_reserva >= :inicio
                  AND r.fecha_reserva < :finExclusivo
                GROUP BY p.id, p.nombre, d.nombre, p.estado, p.precio
                ORDER BY ingresos_generados DESC, p.id ASC
                """;

        // Nota: en SQL nativo, si algún motor no acepta el alias en ORDER BY con expresión agregada,
        // puedes ordenar por SUM(CASE WHEN r.estado = 'CONFIRMADA' THEN r.precio_total ELSE 0 END) DESC.
        String sqlSeguro = sql.replace(
                "ORDER BY ingresos_generados DESC, p.id ASC",
                "ORDER BY COALESCE(SUM(CASE WHEN r.estado = 'CONFIRMADA' THEN r.precio_total ELSE 0 END), 0) DESC, p.id ASC"
        );

        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery(sqlSeguro)
                .setParameter("inicio", inicio)
                .setParameter("finExclusivo", finExclusivo)
                .getResultList();

        List<FilaPaqueteReporte> resultado = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            resultado.add(new FilaPaqueteReporte(
                    toLong(row[0]),
                    (String) row[1],
                    (String) row[2],
                    parseEnum(EstadoPaquete.class, row[3]),
                    toBigDecimal(row[4]),
                    toLong(row[5]),
                    toLong(row[6]),
                    toLong(row[7]),
                    toBigDecimal(row[8])
            ));
        }
        return resultado;
    }

    @Override
    public List<FilaDestinoReporte> listarResumenDestinos(LocalDateTime inicio, LocalDateTime finExclusivo) {
        String sql = """
                SELECT d.id_destino,
                       d.nombre,
                       d.ubicacion,
                       (SELECT COUNT(*) FROM paquetes p2 WHERE p2.destino_id = d.id_destino AND p2.estado = 'PUBLICADO'),
                       COALESCE(SUM(CASE WHEN r.estado = 'CONFIRMADA' THEN 1 ELSE 0 END), 0),
                       COALESCE(SUM(CASE WHEN r.estado = 'CONFIRMADA' THEN r.cantidad_personas ELSE 0 END), 0),
                       COALESCE(SUM(CASE WHEN r.estado = 'CONFIRMADA' THEN r.precio_total ELSE 0 END), 0)
                FROM destinos d
                JOIN paquetes p ON p.destino_id = d.id_destino
                JOIN salidas_programadas sp ON sp.paquete_id = p.id
                JOIN reservas r ON r.salida_id = sp.id
                WHERE r.fecha_reserva >= :inicio
                  AND r.fecha_reserva < :finExclusivo
                GROUP BY d.id_destino, d.nombre, d.ubicacion
                ORDER BY COALESCE(SUM(CASE WHEN r.estado = 'CONFIRMADA' THEN r.precio_total ELSE 0 END), 0) DESC, d.id_destino ASC
                """;

        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery(sql)
                .setParameter("inicio", inicio)
                .setParameter("finExclusivo", finExclusivo)
                .getResultList();

        BigDecimal totalIngresosMes = BigDecimal.ZERO;
        List<Object[]> validRows = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            BigDecimal ingresoDestino = toBigDecimal(row[6]);
            totalIngresosMes = totalIngresosMes.add(ingresoDestino);
            validRows.add(row);
        }

        List<FilaDestinoReporte> resultado = new ArrayList<>(validRows.size());
        for (Object[] row : validRows) {
            BigDecimal ingresoDestino = toBigDecimal(row[6]);
            BigDecimal participacion = totalIngresosMes.compareTo(BigDecimal.ZERO) == 0
                    ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                    : ingresoDestino.multiply(BigDecimal.valueOf(100))
                            .divide(totalIngresosMes, 2, RoundingMode.HALF_UP);

            resultado.add(new FilaDestinoReporte(
                    toLong(row[0]),
                    (String) row[1],
                    (String) row[2],
                    toLong(row[3]),
                    toLong(row[4]),
                    toLong(row[5]),
                    ingresoDestino,
                    participacion
            ));
        }
        return resultado;
    }

    private Long toLong(Object val) {
        return val == null ? null : ((Number) val).longValue();
    }

    private int toInt(Object val) {
        return val == null ? 0 : ((Number) val).intValue();
    }

    private BigDecimal toBigDecimal(Object val) {
        if (val == null) {
            return BigDecimal.ZERO;
        }
        if (val instanceof BigDecimal bd) {
            return bd;
        }
        return new BigDecimal(val.toString());
    }

    private LocalDateTime toLocalDateTime(Object val) {
        if (val == null) {
            return null;
        }
        if (val instanceof LocalDateTime ldt) {
            return ldt;
        }
        if (val instanceof Timestamp ts) {
            return ts.toLocalDateTime();
        }
        return LocalDateTime.parse(val.toString());
    }

    private LocalDate toLocalDate(Object val) {
        if (val == null) {
            return null;
        }
        if (val instanceof LocalDate ld) {
            return ld;
        }
        if (val instanceof Date d) {
            return d.toLocalDate();
        }
        return LocalDate.parse(val.toString());
    }

    private <E extends Enum<E>> E parseEnum(Class<E> enumClass, Object val) {
        if (val == null) {
            return null;
        }
        return Enum.valueOf(enumClass, val.toString());
    }
}