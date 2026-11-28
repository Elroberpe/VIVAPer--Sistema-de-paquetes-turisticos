package com.visiontour.pago.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.visiontour.common.exception.AccesoDenegadoNegocioException;
import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.pago.dto.ComprobanteArchivoResponse;
import com.visiontour.reserva.service.ReservaService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;

@ExtendWith(MockitoExtension.class)
class ComprobanteConsultaServiceTests {

    @Mock
    private ReservaService reservaService;

    @Mock
    private PagoService pagoService;

    @InjectMocks
    private ComprobanteConsultaService consultaService;

    @Test
    void verificaAccesoAntesDeConsultarComprobante() {
        ComprobanteArchivoResponse esperado =
                new ComprobanteArchivoResponse(new ByteArrayResource(new byte[] {1, 2}), "image/jpeg");
        when(pagoService.obtenerComprobante(51L, 1, true)).thenReturn(esperado);

        ComprobanteArchivoResponse actual = consultaService.obtener(51L, 99L, true, 1);

        assertThat(actual).isSameAs(esperado);
        InOrder orden = inOrder(reservaService, pagoService);
        orden.verify(reservaService).verificarAcceso(51L, 99L, true);
        orden.verify(pagoService).obtenerComprobante(51L, 1, true);
    }

    @Test
    void rechazaVersionFueraDeRangoAntesDeConsultarReserva() {
        assertThatThrownBy(() -> consultaService.obtener(51L, 10L, false, 3))
                .isInstanceOf(SolicitudInvalidaException.class);
        verifyNoInteractions(reservaService, pagoService);
    }

    @Test
    void propagaAccesoDenegadoSinLeerArchivo() {
        doThrow(new AccesoDenegadoNegocioException("No autorizado"))
                .when(reservaService).verificarAcceso(51L, 20L, false);

        assertThatThrownBy(() -> consultaService.obtener(51L, 20L, false, null))
                .isInstanceOf(AccesoDenegadoNegocioException.class);
        verifyNoInteractions(pagoService);
    }
}
