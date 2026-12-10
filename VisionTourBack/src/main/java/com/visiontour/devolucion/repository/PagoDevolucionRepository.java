package com.visiontour.devolucion.repository;

import com.visiontour.devolucion.entity.PagoDevolucion;
import com.visiontour.pago.enums.CuentaReceptora;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PagoDevolucionRepository
        extends JpaRepository<PagoDevolucion, Long> {

    boolean existsByPagoId(Long pagoId);

    boolean existsByCuentaOrigenAndReferenciaOperacion(
            CuentaReceptora cuentaOrigen,
            String referenciaOperacion
    );

    Optional<PagoDevolucion> findByPagoReservaId(Long reservaId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from PagoDevolucion d where d.pago.id = :pagoId")
    Optional<PagoDevolucion> findByPagoIdForUpdate(
            @Param("pagoId") Long pagoId
    );

    @Query("select d from PagoDevolucion d join fetch d.pago p where p.reserva.id in :reservaIds")
    List<PagoDevolucion> findByReservaIds(
            @Param("reservaIds") Collection<Long> reservaIds
    );
}