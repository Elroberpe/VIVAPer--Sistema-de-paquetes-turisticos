package com.visiontour.sprint2;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.JsonNode;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas integradas E2E de seguridad (401/403 por rol, propiedad y versión de comprobante)
 * y validación estricta de archivos (corruptos, extensión/MIME falsos y exceso de 5 MiB).
 */
class Sprint2SeguridadYArchivosE2ETests extends Sprint2E2EBase {

    @Test
    void seguridad401SinJwtY403EntreClientesYEndpointsAdmin() throws Exception {
        LocalDate fechaSalida = AHORA_INICIAL.toLocalDate().plusDays(10);
        BigDecimal precio = new BigDecimal("380.00");
        JsonNode paquete = crearPaquetePublicado(
                "Paquete Seguridad", precio, fechaSalida, 10,
                List.of(psTransporteAId), "seg.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"));
        long paqueteId = paquete.get("id").asLong();
        long salidaId = paquete.get("salidas").get(0).get("id").asLong();

        // Cliente 1 crea una reserva, Admin la observa y Cliente 1 reenvía v2.
        String respReserva = crearReservaHttp(tokenCliente1, salidaId, 2, precio, "YAPE",
                "v1.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long reservaId = jsonMapper.readTree(respReserva).get("id").asLong();

        observarPagoHttp(reservaId, 1, "Imagen poco clara", false).andExpect(status().isOk());
        reenviarComprobanteHttp(tokenCliente1, reservaId, "PLIN",
                "v2.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"))
                .andExpect(status().isOk());

        // 1) Sin JWT -> 401 en rutas protegidas.
        mockMvc.perform(get("/api/paquetes")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/reservas")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/reservas/mis-reservas")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/reservas/" + reservaId)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/reservas/" + reservaId + "/comprobante")).andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/reservas/" + reservaId + "/aprobar")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());

        // 2) Otro cliente (cliente 2) no puede consultar ni reenviar sobre la reserva de cliente 1 -> 403.
        mockMvc.perform(get("/api/reservas/" + reservaId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCliente2))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/reservas/" + reservaId + "/comprobante")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCliente2))
                .andExpect(status().isForbidden());
        reenviarComprobanteHttp(tokenCliente2, reservaId, "YAPE",
                "intruso.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"))
                .andExpect(status().isForbidden());

        // 3) El cliente propietario no puede pedir ?numeroVersion=1 tras haber reenviado v2 -> 403;
        //    sí puede pedir sin parámetro o ?numeroVersion=2 -> 200.
        mockMvc.perform(get("/api/reservas/" + reservaId + "/comprobante")
                        .param("numeroVersion", "1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCliente1))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/reservas/" + reservaId + "/comprobante")
                        .param("numeroVersion", "2")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCliente1))
                .andExpect(status().isOk());

        // 4) Un cliente no puede invocar endpoints exclusivos de ADMIN -> 403.
        mockMvc.perform(get("/api/paquetes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCliente1))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/paquetes/" + paqueteId + "/estado")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCliente1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estado\":\"INACTIVO\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/paquetes/" + paqueteId + "/salidas")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCliente1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fechaSalida\":\"" + fechaSalida.plusDays(4) + "\",\"cuposTotales\":10}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/reservas")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCliente1))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/reservas/" + reservaId + "/retener")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCliente1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"Intento cliente\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/reservas/" + reservaId + "/aprobar")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCliente1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"numeroVersion\":2,\"movimiento\":{\"cuentaReceptora\":\"BCP_01\",\"referenciaOperacion\":\"123\",\"importeVerificado\":760.00}}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/reservas/" + reservaId + "/observar")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCliente1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"Intento cliente\",\"requiereRevisionManual\":false,\"numeroVersion\":2}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/reservas/" + reservaId + "/resolver")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCliente1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"CANCELAR_SIN_ABONO\",\"numeroVersion\":2,\"motivo\":\"Intento cliente\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void rechazaArchivosCorruptosExtensionMimeFalsosYMayoresA5Mib() throws Exception {
        LocalDate fechaSalida = AHORA_INICIAL.toLocalDate().plusDays(10);
        BigDecimal precio = new BigDecimal("290.00");
        JsonNode paquete = crearPaquetePublicado(
                "Paquete Archivos", precio, fechaSalida, 10,
                List.of(psTransporteAId), "ok.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"));
        long salidaId = paquete.get("salidas").get(0).get("id").asLong();

        byte[] pngReal = crearImagenReal("png");
        byte[] pngCorrupto = new byte[12];
        System.arraycopy(pngReal, 0, pngCorrupto, 0, 12);
        byte[] excede5Mib = new byte[(5 * 1024 * 1024) + 1];

        // 1) En Reserva: archivo corrupto -> 400 SOLICITUD_INVALIDA.
        crearReservaHttp(tokenCliente1, salidaId, 1, precio, "YAPE",
                "corrupto.png", MediaType.IMAGE_PNG_VALUE, pngCorrupto)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("SOLICITUD_INVALIDA"));

        // 2) En Reserva: extensión/MIME falsos (PNG disfrazado de JPG o extensión .gif) -> 415 TIPO_CONTENIDO_NO_SOPORTADO.
        crearReservaHttp(tokenCliente1, salidaId, 1, precio, "YAPE",
                "disfrazado.jpg", MediaType.IMAGE_JPEG_VALUE, pngReal)
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.codigo").value("TIPO_CONTENIDO_NO_SOPORTADO"));

        crearReservaHttp(tokenCliente1, salidaId, 1, precio, "YAPE",
                "animado.gif", "image/gif", pngReal)
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.codigo").value("TIPO_CONTENIDO_NO_SOPORTADO"));

        // 3) En Reserva: archivo > 5 MiB -> 413 CONTENIDO_DEMASIADO_GRANDE.
        crearReservaHttp(tokenCliente1, salidaId, 1, precio, "YAPE",
                "pesado.png", MediaType.IMAGE_PNG_VALUE, excede5Mib)
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.codigo").value("CONTENIDO_DEMASIADO_GRANDE"));

        // 4) En Paquetes: validar también 400 corrupto, 415 extensión/MIME falsos y 413 > 5 MiB.
        String datosPaquete = """
                {
                  "nombre": "Paquete Rechazado",
                  "descripcion": "Validación de imagen",
                  "destinoId": %d,
                  "precio": 200.00,
                  "duracionDias": 1,
                  "servicios": [{"proveedorServicioId": %d}],
                  "itinerario": [{"numeroDia": 1, "descripcion": "Día único"}],
                  "salidas": [{"fechaSalida": "%s", "cuposTotales": 5}]
                }
                """.formatted(destinoId, psTransporteAId, fechaSalida);
        var partDatos = new MockMultipartFile("datos", "", MediaType.APPLICATION_JSON_VALUE,
                datosPaquete.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/paquetes")
                        .file(partDatos)
                        .file(new MockMultipartFile("imagen", "corrupto.png", MediaType.IMAGE_PNG_VALUE, pngCorrupto))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdmin))
                .andExpect(status().isBadRequest());

        mockMvc.perform(multipart("/api/paquetes")
                        .file(partDatos)
                        .file(new MockMultipartFile("imagen", "falsa.jpg", MediaType.IMAGE_JPEG_VALUE, pngReal))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdmin))
                .andExpect(status().isUnsupportedMediaType());

        mockMvc.perform(multipart("/api/paquetes")
                        .file(partDatos)
                        .file(new MockMultipartFile("imagen", "gigante.png", MediaType.IMAGE_PNG_VALUE, excede5Mib))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdmin))
                .andExpect(status().isContentTooLarge());
    }
}
