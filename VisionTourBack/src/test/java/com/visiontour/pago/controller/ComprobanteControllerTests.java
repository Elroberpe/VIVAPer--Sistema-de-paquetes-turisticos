package com.visiontour.pago.controller;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.visiontour.common.exception.GlobalExceptionHandler;
import com.visiontour.pago.dto.ComprobanteArchivoResponse;
import com.visiontour.pago.dto.PagoRevisionResponse;
import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.pago.enums.MetodoPago;
import com.visiontour.pago.service.ComprobanteConsultaService;
import com.visiontour.reserva.enums.EstadoReserva;
import com.visiontour.workflow.ReservaPagoWorkflowService;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class ComprobanteControllerTests {

    @Mock
    private ComprobanteConsultaService comprobanteConsultaService;

    @Mock
    private ReservaPagoWorkflowService workflowService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        ComprobanteController controller = new ComprobanteController(comprobanteConsultaService, workflowService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void obtenerComprobanteDevuelveBytesYCabecerasSeguras() throws Exception {
        byte[] bytes = new byte[] {10, 20, 30};
        when(comprobanteConsultaService.obtener(51L, 99L, true, 1))
                .thenReturn(new ComprobanteArchivoResponse(new ByteArrayResource(bytes), "image/webp"));

        var adminAuth = new TestingAuthenticationToken("99", null, "ROLE_ADMIN");

        mockMvc.perform(get("/api/reservas/51/comprobante")
                        .param("numeroVersion", "1")
                        .principal(adminAuth))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/webp"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "inline"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(bytes));
    }

    @Test
    void reenviarComprobanteDelegaEnWorkflowYDevuelveRevision() throws Exception {
        MockMultipartFile file = new MockMultipartFile("comprobante", "v2.png", "image/png", new byte[] {1, 2, 3});
        PagoRevisionResponse respuesta = new PagoRevisionResponse(
                51L,
                EstadoReserva.PENDIENTE,
                EstadoPago.EN_REVISION,
                MetodoPago.PLIN,
                2,
                null,
                true,
                false,
                false);
        when(workflowService.reenviar(eq(51L), eq(10L), eq(MetodoPago.PLIN), eq(file)))
                .thenReturn(respuesta);

        var clienteAuth = new TestingAuthenticationToken("10", null, "ROLE_CLIENTE");

        mockMvc.perform(multipart(HttpMethod.PUT, "/api/reservas/51/comprobante")
                        .file(file)
                        .param("metodoPago", "PLIN")
                        .principal(clienteAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservaId").value(51))
                .andExpect(jsonPath("$.estadoPago").value("EN_REVISION"))
                .andExpect(jsonPath("$.metodoPago").value("PLIN"))
                .andExpect(jsonPath("$.numeroVersion").value(2))
                .andExpect(jsonPath("$.reenvioUtilizado").value(true));

        verify(workflowService).reenviar(51L, 10L, MetodoPago.PLIN, file);
    }
}
