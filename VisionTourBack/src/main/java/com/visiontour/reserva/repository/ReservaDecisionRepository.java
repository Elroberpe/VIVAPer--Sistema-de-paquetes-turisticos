package com.visiontour.reserva.repository;

import com.visiontour.reserva.entity.ReservaDecision;
import com.visiontour.reserva.enums.AccionReserva;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repositorio para el historial mínimo de decisiones registradas sobre reservas.
 */
public interface ReservaDecisionRepository extends JpaRepository<ReservaDecision, Long> {

    List<ReservaDecision> findByReservaIdOrderByFechaAscIdAsc(Long reservaId);

    Optional<ReservaDecision> findFirstByReservaIdAndAccionOrderByFechaDescIdDesc(
            Long reservaId, AccionReserva accion);
}
