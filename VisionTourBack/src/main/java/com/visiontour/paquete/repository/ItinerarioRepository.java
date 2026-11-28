package com.visiontour.paquete.repository;

import com.visiontour.paquete.entity.ItinerarioDia;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repositorio para el itinerario por días de un paquete turístico.
 */
public interface ItinerarioRepository extends JpaRepository<ItinerarioDia, Long> {

    List<ItinerarioDia> findByPaqueteIdOrderByNumeroDiaAsc(Long paqueteId);
}
