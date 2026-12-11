package com.visiontour.devolucion.service;

import com.visiontour.common.exception.AccesoDenegadoNegocioException;
import com.visiontour.pago.dto.ComprobanteArchivoResponse;
import com.visiontour.reserva.service.ReservaService;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.InOrder;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DevolucionConsultaServiceTests {

    @Mock
    private ReservaService reservaService;

    @Mock
    private DevolucionService devolucionService;

    @InjectMocks
    private DevolucionConsultaService consultaService;

    @Test
    void debeVerificarAccesoAntesDeConsultarComprobante() {

        ComprobanteArchivoResponse esperado =
                new ComprobanteArchivoResponse(
                        new ByteArrayResource(new byte[]{1, 2, 3}),
                        "image/png"
                );

        when(devolucionService.obtenerComprobante(51L))
                .thenReturn(esperado);

        var resultado = consultaService.obtenerComprobante(
                51L, 10L, false
        );

        assertThat(resultado).isSameAs(esperado);

        InOrder orden = inOrder(reservaService, devolucionService);

        orden.verify(reservaService)
                .verificarAcceso(51L, 10L, false);

        orden.verify(devolucionService)
                .obtenerComprobante(51L);
    }

    @Test
    void debeDenegarAccesoSinConsultarArchivo() {

        doThrow(new AccesoDenegadoNegocioException(
                "No tiene acceso a esta reserva."
        )).when(reservaService)
                .verificarAcceso(51L, 20L, false);

        assertThatThrownBy(() ->
                consultaService.obtenerComprobante(51L, 20L, false)
        ).isInstanceOf(AccesoDenegadoNegocioException.class);

        verifyNoInteractions(devolucionService);
    }
}