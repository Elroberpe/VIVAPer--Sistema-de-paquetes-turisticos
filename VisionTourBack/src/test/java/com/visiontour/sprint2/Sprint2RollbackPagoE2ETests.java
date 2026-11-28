package com.visiontour.sprint2;

import com.visiontour.pago.service.ComprobanteStorageService;
import com.visiontour.pago.service.PagoService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Prueba E2E aislada con @MockitoSpyBean sobre PagoService para provocar un fallo tras guardar
 * el comprobante en disco y verificar el rollback total de reservas y la limpieza compensatoria.
 */
class Sprint2RollbackPagoE2ETests extends Sprint2E2EBase {

    @MockitoSpyBean
    private PagoService pagoService;

    @Autowired
    private ComprobanteStorageService comprobanteStorageService;

    @Test
    void falloEnPagoServiceDuranteCrearReservaRevierteReservasYEliminaArchivoEnDisco() throws Exception {
        LocalDate fechaSalida = AHORA_INICIAL.toLocalDate().plusDays(10);
        BigDecimal precio = new BigDecimal("450.00");
        JsonNode paquete = crearPaquetePublicado(
                "Paquete Rollback", precio, fechaSalida, 10,
                List.of(psTransporteAId), "rb.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"));
        long salidaId = paquete.get("salidas").get(0).get("id").asLong();

        // Simulamos que PagoService escribe el archivo dentro de la transacción activa y luego falla antes del commit.
        doAnswer(invocation -> {
            MultipartFile archivo = invocation.getArgument(2);
            comprobanteStorageService.guardar(archivo);
            throw new IllegalStateException("Fallo provocado en PagoService para probar rollback");
        }).when(pagoService).registrarPagoInicial(anyLong(), any(), any(), any());

        crearReservaHttp(tokenCliente1, salidaId, 2, precio, "YAPE",
                "comprobante-rollback.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.codigo").value("ERROR_INTERNO"));

        // La reserva creada previamente en la misma transacción debe haberse revertido por completo
        // y el archivo guardado en disco debe haber sido eliminado por la compensación de rollback.
        assertThat(reservaRepository.count()).isZero();
        assertThat(pagoRepository.count()).isZero();
        assertThat(pagoComprobanteRepository.count()).isZero();
        assertThat(contarArchivos(dirPagos)).isZero();
        assertThat(disponibilidadSalidaService.consultar(salidaId, AHORA_INICIAL).cuposDisponibles()).isEqualTo(10);
    }
}
