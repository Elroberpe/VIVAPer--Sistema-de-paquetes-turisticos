package com.visiontour.dashboard.repository;

import com.visiontour.pago.entity.Pago;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DashboardFinancieroRepository
        extends Repository<Pago, Long> {

    @Query(value = """
            SELECT COALESCE(SUM(r.precio_total), 0)
            FROM pagos p
            JOIN reservas r ON r.id = p.reserva_id
            JOIN pago_comprobantes pc ON pc.pago_id = p.id
            WHERE p.estado = 'APROBADO'
              AND pc.estado = 'APROBADO'
              AND pc.fecha_revision >= :desde
              AND pc.fecha_revision < :hasta
            """, nativeQuery = true)
    BigDecimal sumarIngresosAprobados(
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta);

    @Query(value = """
            SELECT COALESCE(SUM(d.monto_devuelto), 0)
            FROM pago_devoluciones d
            JOIN pagos p ON p.id = d.pago_id
            WHERE p.estado = 'RECHAZADO'
              AND d.fecha_solicitud >= :desde
              AND d.fecha_solicitud < :hasta
            """, nativeQuery = true)
    BigDecimal sumarIngresosRetenidos(
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta);

    @Query(value = """
            SELECT COALESCE(SUM(d.monto_devuelto), 0)
            FROM pago_devoluciones d
            WHERE d.estado = 'COMPLETADA'
              AND d.fecha_devolucion >= :desde
              AND d.fecha_devolucion < :hasta
            """, nativeQuery = true)
    BigDecimal sumarDevolucionesRealizadas(
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta);
}