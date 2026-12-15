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
        WHERE p.estado = 'APROBADO'
          AND EXISTS (
              SELECT 1
              FROM reserva_decisiones rd
              WHERE rd.reserva_id = r.id
                AND rd.accion = 'CONFIRMACION'
                AND rd.fecha >= :desde
                AND rd.fecha < :hasta
          )
        """, nativeQuery = true)
    BigDecimal sumarIngresosAprobados(
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta);

    @Query(value = """
        SELECT COUNT(*)
        FROM pagos p
        WHERE p.estado = 'APROBADO'
          AND (
              SELECT COUNT(*)
              FROM reserva_decisiones rd
              WHERE rd.reserva_id = p.reserva_id
                AND rd.accion = 'CONFIRMACION'
          ) <> 1
        """, nativeQuery = true)
    long contarPagosAprobadosConConfirmacionInconsistente();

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