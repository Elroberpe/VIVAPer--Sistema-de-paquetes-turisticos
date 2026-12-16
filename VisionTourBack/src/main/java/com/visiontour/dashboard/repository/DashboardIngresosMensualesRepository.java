package com.visiontour.dashboard.repository;

import com.visiontour.pago.entity.Pago;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Consultas agregadas de ingresos confirmados por mes para el dashboard administrativo.
 */
public interface DashboardIngresosMensualesRepository
        extends Repository<Pago, Long> {

    /**
     * Proyección compatible con consultas nativas en H2 y MySQL.
     */
    interface IngresoMesProyeccion {
        int getMes();
        BigDecimal getTotal();
    }

    /**
     * Suma los montos de reservas con pago aprobado agrupados por el mes
     * de su evento CONFIRMACION dentro del rango semiabierto [desde, hasta).
     * Se calcula el mes relativo a :desde con TIMESTAMPADD para respetar el mismo
     * huso horario JDBC con el que Hibernate persiste y filtra las fechas,
     * y no se une pago_comprobantes para evitar duplicar montos con varios envíos.
     */
    @Query(value = """
            SELECT t.mes AS mes,
                   COALESCE(SUM(t.precio_total), 0) AS total
            FROM (
                SELECT CASE
                           WHEN rd.fecha < TIMESTAMPADD(MONTH, 1, CAST(:desde AS DATETIME)) THEN 1
                           WHEN rd.fecha < TIMESTAMPADD(MONTH, 2, CAST(:desde AS DATETIME)) THEN 2
                           WHEN rd.fecha < TIMESTAMPADD(MONTH, 3, CAST(:desde AS DATETIME)) THEN 3
                           WHEN rd.fecha < TIMESTAMPADD(MONTH, 4, CAST(:desde AS DATETIME)) THEN 4
                           WHEN rd.fecha < TIMESTAMPADD(MONTH, 5, CAST(:desde AS DATETIME)) THEN 5
                           WHEN rd.fecha < TIMESTAMPADD(MONTH, 6, CAST(:desde AS DATETIME)) THEN 6
                           WHEN rd.fecha < TIMESTAMPADD(MONTH, 7, CAST(:desde AS DATETIME)) THEN 7
                           WHEN rd.fecha < TIMESTAMPADD(MONTH, 8, CAST(:desde AS DATETIME)) THEN 8
                           WHEN rd.fecha < TIMESTAMPADD(MONTH, 9, CAST(:desde AS DATETIME)) THEN 9
                           WHEN rd.fecha < TIMESTAMPADD(MONTH, 10, CAST(:desde AS DATETIME)) THEN 10
                           WHEN rd.fecha < TIMESTAMPADD(MONTH, 11, CAST(:desde AS DATETIME)) THEN 11
                           ELSE 12
                       END AS mes,
                       r.precio_total
                FROM pagos p
                JOIN reservas r ON r.id = p.reserva_id
                JOIN reserva_decisiones rd
                  ON rd.reserva_id = r.id
                 AND rd.accion = 'CONFIRMACION'
                WHERE p.estado = 'APROBADO'
                  AND rd.fecha >= :desde
                  AND rd.fecha < :hasta
            ) t
            GROUP BY t.mes
            ORDER BY t.mes ASC
            """, nativeQuery = true)
    List<IngresoMesProyeccion> sumarIngresosPorMes(
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta);

    /**
     * Detecta pagos aprobados cuya reserva no tiene exactamente un evento CONFIRMACION.
     */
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
}
