
package com.visiontour.pago.repository;

import com.visiontour.pago.entity.PagoComprobante;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PagoComprobanteRepository
        extends JpaRepository<PagoComprobante, Long> {

    List<PagoComprobante> findByPagoIdOrderByNumeroVersionAsc(Long pagoId);

    Optional<PagoComprobante> findByPagoIdAndNumeroVersion(
            Long pagoId,
            Integer numeroVersion
    );
}
