package com.visiontour.dashboard.repository;

import com.visiontour.dashboard.dto.RankingPaqueteResponse;
import com.visiontour.reserva.entity.Reserva;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DashboardPaquetesRepository
        extends Repository<Reserva, Long> {

    @Query(value = """
            SELECT p.id AS paqueteId, p.nombre, COUNT(r.id) AS cantidadReservas
            FROM reservas r
            JOIN salidas_programadas s ON s.id = r.salida_id
            JOIN paquetes p ON p.id = s.paquete_id
            WHERE r.fecha_reserva >= :desde
              AND r.fecha_reserva < :hasta
            GROUP BY p.id, p.nombre
            ORDER BY COUNT(r.id) DESC, p.id ASC
            LIMIT :limite
            """, nativeQuery = true)
    List<RankingPaqueteResponse> obtenerPaquetesMasSolicitados(
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta,
            @Param("limite") int limite);
}
