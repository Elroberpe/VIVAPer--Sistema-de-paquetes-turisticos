package com.visiontour.pago.repository;

import com.visiontour.pago.entity.PagoComprobante;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repositorio de versiones de comprobantes de pago (máximo 2 versiones por pago).
 */
public interface PagoComprobanteRepository extends JpaRepository<PagoComprobante, Long> {

    List<PagoComprobante> findByPagoIdOrderByNumeroVersionAsc(Long pagoId);

    Optional<PagoComprobante> findByPagoIdAndNumeroVersion(Long pagoId, int numeroVersion);

    Optional<PagoComprobante> findTopByPagoIdOrderByNumeroVersionDesc(Long pagoId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from PagoComprobante c where c.pago.id = :pagoId order by c.numeroVersion desc")
    List<PagoComprobante> findByPagoIdOrderByNumeroVersionDescForUpdate(@Param("pagoId") Long pagoId);

    // Consulta por lote para construir resúmenes de pago en listados sin problemas N+1.
    @Query("""
            select c from PagoComprobante c
            join fetch c.pago p
            where p.reserva.id in :reservaIds
            order by p.reserva.id asc, c.numeroVersion desc
            """)
    List<PagoComprobante> findPorReservaIdsOrdenadoPorVersionDesc(@Param("reservaIds") Collection<Long> reservaIds);
}
