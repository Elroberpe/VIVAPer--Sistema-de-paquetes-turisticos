package com.visiontour.dashboard.repository;

import com.visiontour.dashboard.dto.RankingDestinoResponse;
import com.visiontour.reserva.entity.Reserva;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DashboardDestinosRepository
        extends Repository<Reserva, Long> {

    @Query(value = """
            SELECT d.id_destino AS destinoId, d.nombre, COUNT(r.id) AS cantidadReservas
            FROM reservas r
            JOIN salidas_programadas s ON s.id = r.salida_id
            JOIN paquetes p ON p.id = s.paquete_id
            JOIN destinos d ON d.id_destino = p.destino_id
            WHERE r.fecha_reserva >= :desde
              AND r.fecha_reserva < :hasta
            GROUP BY d.id_destino, d.nombre
            ORDER BY COUNT(r.id) DESC, d.id_destino ASC
            LIMIT :limite
            """, nativeQuery = true)
    List<RankingDestinoResponse> obtenerDestinosMasSolicitados(
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta,
            @Param("limite") int limite);
}
