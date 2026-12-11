package com.visiontour.devolucion.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.visiontour.devolucion.entity.PagoDevolucion;
import com.visiontour.devolucion.repository.PagoDevolucionRepository;
import com.visiontour.devolucion.service.impl.DevolucionAperturaPortAdapter;
import com.visiontour.pago.entity.Pago;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Pruebas unitarias del adaptador que une DevolucionAperturaPort (#7) con el módulo Devoluciones (#8).
 */
@ExtendWith(MockitoExtension.class)
class DevolucionAperturaPortAdapterTests {

    @Mock
    private DevolucionService devolucionService;
    @Mock
    private PagoDevolucionRepository pagoDevolucionRepository;

    private DevolucionAperturaPortAdapter adapter;

    @BeforeEach
    void setUp() {
        adapter = new DevolucionAperturaPortAdapter(devolucionService, pagoDevolucionRepository);
    }

    @Test
    void validarSinDevolucionPreviaDelegaEnDevolucionService() {
        adapter.validarSinDevolucionPrevia(80L);

        verify(devolucionService).validarSinDevolucionPrevia(80L);
    }

    @Test
    void crearPendienteDelegaEnDevolucionService() {
        Pago pago = new Pago();
        LocalDateTime ahora = LocalDateTime.of(2026, 12, 10, 14, 0);

        adapter.crearPendiente(pago, new BigDecimal("700.00"), ahora);

        verify(devolucionService).crearPendiente(pago, new BigDecimal("700.00"), ahora);
    }

    @Test
    void existeParaReservaRetornaTrueSiExisteRegistroYFalseSiNoONull() {
        when(pagoDevolucionRepository.findByPagoReservaId(51L)).thenReturn(Optional.of(new PagoDevolucion()));
        when(pagoDevolucionRepository.findByPagoReservaId(52L)).thenReturn(Optional.empty());

        assertThat(adapter.existeParaReserva(51L)).isTrue();
        assertThat(adapter.existeParaReserva(52L)).isFalse();
        assertThat(adapter.existeParaReserva(null)).isFalse();
        verifyNoInteractions(devolucionService);
    }
}
