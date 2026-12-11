package com.visiontour.reserva;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.pago.enums.MetodoPago;
import com.visiontour.reserva.controller.ReservaController;
import com.visiontour.reserva.dto.CrearReservaRequest;
import com.visiontour.reserva.dto.ReservaDetalleResponse;
import com.visiontour.reserva.dto.ReservasPaginaResponse;
import com.visiontour.reserva.dto.RetenerReservaRequest;
import com.visiontour.reserva.enums.EstadoReserva;
import com.visiontour.reserva.service.ReservaConsultaService;
import com.visiontour.reserva.service.ReservaRetencionService;
import com.visiontour.workflow.ReservaPagoWorkflowService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.multipart.MultipartFile;

@ExtendWith(MockitoExtension.class)
class ReservaControllerTests {

    @Mock
    private ReservaPagoWorkflowService workflowService;
    @Mock
    private ReservaConsultaService consultaService;
    @Mock
    private ReservaRetencionService retencionService;
    @Mock
    private MultipartFile comprobante;

    @InjectMocks
    private ReservaController controller;

    private Authentication authCliente(Long id) {
        TestingAuthenticationToken token = new TestingAuthenticationToken(String.valueOf(id), "n/a", "ROLE_CLIENTE");
        token.setAuthenticated(true);
        return token;
    }

    private Authentication authAdmin(Long id) {
        TestingAuthenticationToken token = new TestingAuthenticationToken(String.valueOf(id), "n/a", "ROLE_ADMIN");
        token.setAuthenticated(true);
        return token;
    }

    private ReservaDetalleResponse detalleDummy(Long id) {
        return new ReservaDetalleResponse(
                id, "Machu Picchu", "Maravilla del mundo", "/api/paquetes/1/imagen", "Cusco", "Cusco, Perú",
                3, 2, LocalDate.of(2026, 12, 28), LocalDate.of(2026, 12, 30), 2, new BigDecimal("800.00"),
                EstadoReserva.PENDIENTE, EstadoPago.EN_REVISION, LocalDateTime.of(2026, 12, 25, 9, 0),
                false, 10L, new BigDecimal("400.00"), MetodoPago.YAPE, 1, LocalDateTime.of(2026, 12, 25, 9, 0),
                null, false, null, false, null, List.of(), List.of(), null, null);
    }

    @Test
    void crearExtraeClienteDeAutenticacionYDevuelve201() {
        CrearReservaRequest datos = new CrearReservaRequest(10L, 2, new BigDecimal("400.00"), MetodoPago.YAPE);
        ReservaDetalleResponse detalle = detalleDummy(51L);
        when(workflowService.crear(7L, datos, comprobante)).thenReturn(detalle);

        ResponseEntity<ReservaDetalleResponse> response = controller.crear(authCliente(7L), datos, comprobante);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isSameAs(detalle);
        verify(workflowService).crear(7L, datos, comprobante);
    }

    @Test
    void listadosYDetalleDeleganConActorYRolDeAutenticacion() {
        ReservasPaginaResponse pagina = new ReservasPaginaResponse(List.of(), 0, 10, 0, 0);
        ReservaDetalleResponse detalle = detalleDummy(51L);

        when(consultaService.listarPropias(7L, 0, 10)).thenReturn(pagina);
        when(consultaService.listarAdministracion(3L, EstadoReserva.OBSERVADA, null, 0, 10)).thenReturn(pagina);
        when(consultaService.obtenerDetalle(51L, 7L, false)).thenReturn(detalle);
        when(retencionService.retener(51L, 3L, new RetenerReservaRequest("Posible abono"))).thenReturn(detalle);

        assertThat(controller.listarPropias(authCliente(7L), 0, 10)).isSameAs(pagina);
        assertThat(controller.listarAdministracion(authAdmin(3L), EstadoReserva.OBSERVADA, null, 0, 10)).isSameAs(pagina);
        assertThat(controller.obtenerDetalle(authCliente(7L), 51L)).isSameAs(detalle);
        assertThat(controller.retener(authAdmin(3L), 51L, new RetenerReservaRequest("Posible abono")))
                .isSameAs(detalle);
    }
}
