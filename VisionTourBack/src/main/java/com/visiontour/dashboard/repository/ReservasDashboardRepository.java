package com.visiontour.dashboard.repository;

import com.visiontour.reserva.entity.Reserva;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface ReservasDashboardRepository extends Repository<Reserva, Long> {

    interface ReservaMesProyeccion {
        int getMes();
        int getCantidadReservas();
    }

    interface ReservaPendienteCandidataProyeccion {
        Long getId();
        String getCliente();
        String getPaquete();
        LocalDateTime getFechaReserva();
        LocalDate getFechaSalida();
        int getCantidadPersonas();
        BigDecimal getImporte();
        String getEstadoReserva();
        String getEstadoPago();
        LocalDateTime getFechaVencimientoCorreccion();
        boolean getRequiereRevisionManual();
    }

    @Query(value = """
            SELECT t.mes AS mes,
                   COUNT(t.id) AS cantidadReservas
            FROM (
                SELECT CASE
                    WHEN r.fecha_reserva < TIMESTAMPADD(MONTH, 1, CAST(:desde AS DATETIME)) THEN 1
                    WHEN r.fecha_reserva < TIMESTAMPADD(MONTH, 2, CAST(:desde AS DATETIME)) THEN 2
                    WHEN r.fecha_reserva < TIMESTAMPADD(MONTH, 3, CAST(:desde AS DATETIME)) THEN 3
                    WHEN r.fecha_reserva < TIMESTAMPADD(MONTH, 4, CAST(:desde AS DATETIME)) THEN 4
                    WHEN r.fecha_reserva < TIMESTAMPADD(MONTH, 5, CAST(:desde AS DATETIME)) THEN 5
                    WHEN r.fecha_reserva < TIMESTAMPADD(MONTH, 6, CAST(:desde AS DATETIME)) THEN 6
                    WHEN r.fecha_reserva < TIMESTAMPADD(MONTH, 7, CAST(:desde AS DATETIME)) THEN 7
                    WHEN r.fecha_reserva < TIMESTAMPADD(MONTH, 8, CAST(:desde AS DATETIME)) THEN 8
                    WHEN r.fecha_reserva < TIMESTAMPADD(MONTH, 9, CAST(:desde AS DATETIME)) THEN 9
                    WHEN r.fecha_reserva < TIMESTAMPADD(MONTH, 10, CAST(:desde AS DATETIME)) THEN 10
                    WHEN r.fecha_reserva < TIMESTAMPADD(MONTH, 11, CAST(:desde AS DATETIME)) THEN 11
                    ELSE 12
                END AS mes,
                r.id
                FROM reservas r
                WHERE r.fecha_reserva >= :desde
                  AND r.fecha_reserva < :hasta
            ) t
            GROUP BY t.mes
            ORDER BY t.mes ASC
            """, nativeQuery = true)
    List<ReservaMesProyeccion> contarReservasPorMes(
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta);

    @Query(value = """
            SELECT r.id AS id,
                   CONCAT(u.nombre, ' ', u.apellido) AS cliente,
                   pk.nombre AS paquete,
                   r.fecha_reserva AS fechaReserva,
                   s.fecha_salida AS fechaSalida,
                   r.cantidad_personas AS cantidadPersonas,
                   r.precio_total AS importe,
                   r.estado AS estadoReserva,
                   pg.estado AS estadoPago,
                   r.fecha_vencimiento_correccion AS fechaVencimientoCorreccion,
                   r.requiere_revision_manual AS requiereRevisionManual
            FROM reservas r
            JOIN usuarios u ON u.id = r.cliente_id
            JOIN salidas_programadas s ON s.id = r.salida_id
            JOIN paquetes pk ON pk.id = s.paquete_id
            JOIN pagos pg ON pg.reserva_id = r.id
            WHERE r.estado IN ('PENDIENTE', 'OBSERVADA')
            ORDER BY r.fecha_reserva ASC, r.id ASC
            """, nativeQuery = true)
    List<ReservaPendienteCandidataProyeccion> listarCandidatasPendientesRevision();
}