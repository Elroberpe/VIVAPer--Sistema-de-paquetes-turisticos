package com.visiontour.pago.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.visiontour.common.exception.ConflictoNegocioException;
import com.visiontour.pago.entity.Pago;
import com.visiontour.pago.entity.PagoComprobante;
import com.visiontour.pago.enums.EstadoComprobante;
import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.pago.enums.MetodoPago;
import com.visiontour.pago.repository.PagoComprobanteRepository;
import com.visiontour.pago.repository.PagoRepository;
import com.visiontour.pago.service.impl.PagoServiceImpl;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Pruebas unitarias de rechazarPagoPorCancelacionConDevolucion en PagoServiceImpl.
 */
@ExtendWith(MockitoExtension.class)
class PagoCancelacionServiceTests {

    @Mock
    private PagoRepository pagoRepository;
    @Mock
    private PagoComprobanteRepository comprobanteRepository;
    @Mock
    private ComprobanteStorageService storageService;
    @Mock
    private EntityManager entityManager;

    private PagoServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PagoServiceImpl(pagoRepository, comprobanteRepository, storageService, entityManager);
    }

    @Test
    void rechazaPagoEnRevisionYRegistraPrimeraRevision() {
        Pago pago = new Pago();
        pago.setId(80L);
        pago.setEstado(EstadoPago.EN_REVISION);

        PagoComprobante v1 = new PagoComprobante();
        v1.setPago(pago);
        v1.setNumeroVersion(1);
        v1.setMetodoPago(MetodoPago.YAPE);
        v1.setEstado(EstadoComprobante.EN_REVISION);

        when(comprobanteRepository.findByPagoIdOrderByNumeroVersionDescForUpdate(80L)).thenReturn(List.of(v1));
        LocalDateTime ahora = LocalDateTime.of(2026, 12, 15, 10, 30);

        service.rechazarPagoPorCancelacionConDevolucion(pago, 99L, ahora);

        assertThat(pago.getEstado()).isEqualTo(EstadoPago.RECHAZADO);
        assertThat(v1.getEstado()).isEqualTo(EstadoComprobante.RECHAZADO);
        assertThat(v1.getRevisadoPor()).isEqualTo(99L);
        assertThat(v1.getFechaRevision()).isEqualTo(ahora);
        assertThat(v1.getMotivoRechazo()).isEqualTo("Reserva cancelada con devolución en trámite");
        verify(pagoRepository).save(pago);
        verify(comprobanteRepository).save(v1);
    }

    @Test
    void pagoYaRechazadoConservaPrimeraRevisionIntacta() {
        Pago pago = new Pago();
        pago.setId(80L);
        pago.setEstado(EstadoPago.RECHAZADO);

        service.rechazarPagoPorCancelacionConDevolucion(pago, 99L, LocalDateTime.of(2026, 12, 15, 10, 30));

        verify(pagoRepository, never()).save(any());
        verify(comprobanteRepository, never()).save(any());
    }

    @Test
    void pagoAprobadoNoPuedeMarcarseRechazado() {
        Pago pago = new Pago();
        pago.setId(80L);
        pago.setEstado(EstadoPago.APROBADO);

        assertThatThrownBy(() -> service.rechazarPagoPorCancelacionConDevolucion(
                pago, 99L, LocalDateTime.of(2026, 12, 15, 10, 30)))
                .isInstanceOf(ConflictoNegocioException.class);
    }
}
