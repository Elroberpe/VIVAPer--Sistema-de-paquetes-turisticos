package com.visiontour.paquete.repository;

import com.visiontour.paquete.entity.SalidaProgramada;
import com.visiontour.paquete.enums.EstadoSalida;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repositorio de salidas programadas con consultas escalares sin bloqueo y bloqueo pesimista ordenado.
 */
public interface SalidaProgramadaRepository extends JpaRepository<SalidaProgramada, Long> {

    // Consulta escalar sin bloqueo para resolver el ID del paquete antes de adquirir locks en orden.
    @Query("select s.paquete.id from SalidaProgramada s where s.id = :salidaId")
    Optional<Long> findPaqueteIdBySalidaId(@Param("salidaId") Long salidaId);

    // Bloquea la fila de la salida sin hacer JOIN implícito para respetar el orden Paquete -> Salida.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from SalidaProgramada s where s.id = :id")
    Optional<SalidaProgramada> findByIdForUpdate(@Param("id") Long id);

    boolean existsByPaqueteIdAndFechaSalida(Long paqueteId, LocalDate fechaSalida);

    List<SalidaProgramada> findByPaqueteIdOrderByFechaSalidaAsc(Long paqueteId);

    List<SalidaProgramada> findByPaqueteIdAndEstadoAndFechaSalidaAfterOrderByFechaSalidaAsc(
            Long paqueteId, EstadoSalida estado, LocalDate fecha);
}
