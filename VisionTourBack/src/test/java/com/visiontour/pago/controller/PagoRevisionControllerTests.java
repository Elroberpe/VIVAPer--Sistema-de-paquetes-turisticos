package com.visiontour.pago.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.visiontour.common.exception.GlobalExceptionHandler;
import com.visiontour.pago.dto.AprobarPagoRequest;
import com.visiontour.pago.dto.MovimientoVerificadoRequest;
import com.visiontour.pago.dto.ObservarPagoRequest;
import com.visiontour.pago.dto.PagoRevisionResponse;
import com.visiontour.pago.dto.ResolverPagoRequest;
import com.visiontour.pago.enums.CuentaReceptora;
import com.visiontour.pago.enums.DecisionResolucion;
import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.pago.enums.MetodoPago;
import com.visiontour.reserva.enums.EstadoReserva;
import com.visiontour.workflow.ReservaPagoWorkflowService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class PagoRevisionControllerTests {

    @Mock
    private ReservaPagoWorkflowService workflowService;

    private MockMvc mockMvc;
    private TestingAuthenticationToken adminAuth;

    @BeforeEach
    void setUp() {
        PagoRevisionController controller = new PagoRevisionController(workflowService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        adminAuth = new TestingAuthenticationToken("99", null, "ROLE_ADMIN");
    }

    @Test
    void aprobarDelegaEnWorkflow() throws Exception {
        AprobarPagoRequest esperado = new AprobarPagoRequest(
                1, new MovimientoVerificadoRequest(CuentaReceptora.BCP_01, "009821", new BigDecimal("800.00")));
        PagoRevisionResponse respuesta = new PagoRevisionResponse(
                51L, EstadoReserva.CONFIRMADA, EstadoPago.APROBADO, MetodoPago.YAPE, 1, null, false, false, false);
        when(workflowService.aprobar(51L, 99L, esperado)).thenReturn(respuesta);

        String json = """
                {
                  "numeroVersion": 1,
                  "movimiento": {
                    "cuentaReceptora": "BCP_01",
                    "referenciaOperacion": "009821",
                    "importeVerificado": 800.00
                  }
                }
                """;

        mockMvc.perform(patch("/api/reservas/51/aprobar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json)
                        .principal(adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoReserva").value("CONFIRMADA"))
                .andExpect(jsonPath("$.estadoPago").value("APROBADO"));

        verify(workflowService).aprobar(51L, 99L, esperado);
    }

    @Test
    void observarConMotivoVacioDevuelve400() throws Exception {
        String jsonInvalido = """
                {
                  "motivo": "   ",
                  "requiereRevisionManual": false,
                  "numeroVersion": 1
                }
                """;

        mockMvc.perform(patch("/api/reservas/51/observar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonInvalido)
                        .principal(adminAuth))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("ERROR_VALIDACION"));

        verifyNoInteractions(workflowService);
    }

    @Test
    void observarYResolverDeleganEnWorkflow() throws Exception {
        ObservarPagoRequest obsReq = new ObservarPagoRequest("Imagen borrosa", true, 1);
        PagoRevisionResponse obsResp = new PagoRevisionResponse(
                51L,
                EstadoReserva.OBSERVADA,
                EstadoPago.RECHAZADO,
                MetodoPago.YAPE,
                1,
                LocalDateTime.of(2026, 12, 26, 10, 0, 0),
                false,
                true,
                false);
        when(workflowService.observar(51L, 99L, obsReq)).thenReturn(obsResp);

        mockMvc.perform(patch("/api/reservas/51/observar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"motivo":"Imagen borrosa","requiereRevisionManual":true,"numeroVersion":1}
                                """)
                        .principal(adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoReserva").value("OBSERVADA"))
                .andExpect(jsonPath("$.requiereRevisionManual").value(true));

        ResolverPagoRequest resReq = new ResolverPagoRequest(
                DecisionResolucion.CANCELAR_SIN_ABONO, 1, "No hubo abono", null);
        PagoRevisionResponse resResp = new PagoRevisionResponse(
                51L, EstadoReserva.CANCELADA, EstadoPago.RECHAZADO, MetodoPago.YAPE, 1, null, false, false, false);
        when(workflowService.resolver(51L, 99L, resReq)).thenReturn(resResp);

        mockMvc.perform(patch("/api/reservas/51/resolver")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"decision":"CANCELAR_SIN_ABONO","numeroVersion":1,"motivo":"No hubo abono"}
                                """)
                        .principal(adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoReserva").value("CANCELADA"))
                .andExpect(jsonPath("$.estadoPago").value("RECHAZADO"));
    }
}
