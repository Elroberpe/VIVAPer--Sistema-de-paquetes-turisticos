package com.visiontour.pago.repository;

import com.visiontour.pago.entity.Pago;
import com.visiontour.pago.enums.CuentaReceptora;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repositorio para gestionar el pago único por reserva y bloquearlo en escrituras coordinadas.
 */
public interface PagoRepository extends JpaRepository<Pago, Long> {

    Optional<Pago> findByReservaId(Long reservaId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Pago p where p.reserva.id = :reservaId")
    Optional<Pago> findByReservaIdForUpdate(@Param("reservaId") Long reservaId);

    boolean existsByCuentaReceptoraAndReferenciaOperacion(
            CuentaReceptora cuentaReceptora, String referenciaOperacion);

    // Verifica que el abono bancario no haya sido utilizado en otro pago distinto al actual.
    boolean existsByCuentaReceptoraAndReferenciaOperacionAndIdNot(
            CuentaReceptora cuentaReceptora, String referenciaOperacion, Long id);

    // Consulta por lote para evitar consultas N+1 al listar reservas.
    List<Pago> findByReservaIdIn(Collection<Long> reservaIds);
}
