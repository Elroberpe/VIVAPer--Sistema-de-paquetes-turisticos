package com.visiontour.reserva;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.visiontour.common.exception.ConflictoNegocioException;
import com.visiontour.common.exception.GlobalExceptionHandler;
import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.reserva.controller.ReservaCancelacionController;
import com.visiontour.reserva.dto.CancelacionReservaResponse;
import com.visiontour.reserva.dto.CancelarReservaRequest;
import com.visiontour.reserva.enums.EstadoReserva;
import com.visiontour.reserva.enums.ResultadoCierre;
import com.visiontour.workflow.ReservaCancelacionWorkflowService;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * Pruebas HTTP y de validación del controlador ReservaCancelacionController.
 */
@ExtendWith(MockitoExtension.class)
class ReservaCancelacionControllerTests {

    @Mock
    private ReservaCancelacionWorkflowService workflowService;

    private MockMvc mockMvc;
    private TestingAuthenticationToken adminAuth;

    @BeforeEach
    void setUp() {
        ReservaCancelacionController controller = new ReservaCancelacionController(workflowService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        adminAuth = new TestingAuthenticationToken("99", null, "ROLE_ADMIN");
    }

    @Test
    void cancelarDelegaEnWorkflowYDevuelveCancelacionReservaResponse() throws Exception {
        CancelarReservaRequest esperado = new CancelarReservaRequest("Cliente desistió", null);
        CancelacionReservaResponse respuesta = new CancelacionReservaResponse(
                51L, EstadoReserva.CANCELADA, EstadoPago.APROBADO,
                ResultadoCierre.CON_DEVOLUCION, true, 70, new BigDecimal("700.00"));
        when(workflowService.cancelar(51L, 99L, esperado)).thenReturn(respuesta);

        String json = """
                {
                  "motivo": "Cliente desistió"
                }
                """;

        mockMvc.perform(patch("/api/reservas/51/cancelar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json)
                        .principal(adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservaId").value(51))
                .andExpect(jsonPath("$.estadoReserva").value("CANCELADA"))
                .andExpect(jsonPath("$.estadoPago").value("APROBADO"))
                .andExpect(jsonPath("$.resultadoCierre").value("CON_DEVOLUCION"))
                .andExpect(jsonPath("$.requiereDevolucion").value(true))
                .andExpect(jsonPath("$.porcentajeAplicado").value(70))
                .andExpect(jsonPath("$.montoDevuelto").value(700.0));

        verify(workflowService).cancelar(51L, 99L, esperado);
    }

    @Test
    void cancelarRetenidaDeserializaMontoDevolucionYDelegaEnWorkflow() throws Exception {
        CancelarReservaRequest esperado = new CancelarReservaRequest("Abono parcial", new BigDecimal("400.00"));
        CancelacionReservaResponse respuesta = new CancelacionReservaResponse(
                52L, EstadoReserva.CANCELADA, EstadoPago.RECHAZADO,
                ResultadoCierre.CON_DEVOLUCION, true, 100, new BigDecimal("400.00"));
        when(workflowService.cancelar(52L, 99L, esperado)).thenReturn(respuesta);

        String json = """
                {
                  "motivo": "Abono parcial",
                  "montoDevolucion": 400.00
                }
                """;

        mockMvc.perform(patch("/api/reservas/52/cancelar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json)
                        .principal(adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.montoDevuelto").value(400.0))
                .andExpect(jsonPath("$.requiereDevolucion").value(true));

        verify(workflowService).cancelar(52L, 99L, esperado);
    }

    @Test
    void cancelarRechazaMotivoVacioCon400() throws Exception {
        String json = """
                {
                  "motivo": "   "
                }
                """;

        mockMvc.perform(patch("/api/reservas/51/cancelar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json)
                        .principal(adminAuth))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("ERROR_VALIDACION"));

        verifyNoInteractions(workflowService);
    }

    @Test
    void cancelarPropaga409ConCodigoDeNegocio() throws Exception {
        CancelarReservaRequest esperado = new CancelarReservaRequest("Tardío", null);
        when(workflowService.cancelar(51L, 99L, esperado))
                .thenThrow(new ConflictoNegocioException("SALIDA_YA_INICIADA", "La salida ya ocurrió."));

        mockMvc.perform(patch("/api/reservas/51/cancelar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"Tardío\"}")
                        .principal(adminAuth))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("SALIDA_YA_INICIADA"));
    }

    @Test
    void endpointRequiereRolAdmin() throws NoSuchMethodException {
        Method metodo = ReservaCancelacionController.class.getMethod(
                "cancelar", Authentication.class, Long.class, CancelarReservaRequest.class);
        PreAuthorize preAuthorize = metodo.getAnnotation(PreAuthorize.class);
        assertThat(preAuthorize).isNotNull();
        assertThat(preAuthorize.value()).isEqualTo("hasRole('ADMIN')");
    }
}
