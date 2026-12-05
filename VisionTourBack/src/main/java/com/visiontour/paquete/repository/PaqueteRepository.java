package com.visiontour.paquete.repository;

import com.visiontour.paquete.entity.PaqueteTuristico;
import com.visiontour.paquete.enums.EstadoPaquete;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repositorio principal para paquetes turísticos y bloqueo pesimista en operaciones críticas.
 */
public interface PaqueteRepository extends JpaRepository<PaqueteTuristico, Long>, JpaSpecificationExecutor<PaqueteTuristico> {

    // Carga el destino (@ManyToOne) en la misma consulta paginada sin romper el conteo ni la paginación en BD.
    @Override
    @EntityGraph(attributePaths = "destino")
    Page<PaqueteTuristico> findAll(Specification<PaqueteTuristico> spec, Pageable pageable);

    // Adquiere bloqueo de escritura sobre el paquete antes de desactivar, agregar salidas o crear reservas.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PaqueteTuristico p where p.id = :id")
    Optional<PaqueteTuristico> findByIdForUpdate(@Param("id") Long id);

    @Query("select p from PaqueteTuristico p join fetch p.destino where p.id = :id")
    Optional<PaqueteTuristico> findByIdConDestino(@Param("id") Long id);

    @Query("select p from PaqueteTuristico p join fetch p.destino where p.id = :id and p.estado = :estado")
    Optional<PaqueteTuristico> findByIdAndEstadoConDestino(@Param("id") Long id, @Param("estado") EstadoPaquete estado);
}
