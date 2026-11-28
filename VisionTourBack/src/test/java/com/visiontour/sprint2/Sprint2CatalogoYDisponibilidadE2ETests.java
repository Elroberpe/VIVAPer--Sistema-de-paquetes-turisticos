package com.visiontour.sprint2;

import com.visiontour.paquete.entity.PaqueteTuristico;
import com.visiontour.reserva.dto.DisponibilidadSalidaResponse;
import com.visiontour.reserva.entity.Reserva;
import com.visiontour.reserva.entity.ReservaDecision;
import com.visiontour.reserva.enums.AccionReserva;
import com.visiontour.reserva.enums.EstadoReserva;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas integradas E2E de catálogo público/administrativo, imágenes, cálculo único de cupos,
 * vencimientos ordinarios antes de salida, retenciones automáticas y desactivación de paquetes.
 */
class Sprint2CatalogoYDisponibilidadE2ETests extends Sprint2E2EBase {

    @Test
    void catalogoPublicoDeduceServiciosUnicosSirveImagenesRealesYOcultaInactivos() throws Exception {
        LocalDate fechaSalida = AHORA_INICIAL.toLocalDate().plusDays(10);

        // Admin crea paquete PUBLICADO con imagen PNG y 2 proveedores para un mismo servicio + otro servicio.
        JsonNode paquetePng = crearPaquetePublicado(
                "Aventura Cusco PNG", new BigDecimal("500.00"), fechaSalida, 15,
                List.of(psTransporteAId, psTransporteBId, psGuiaAId),
                "portada.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"));
        long paquetePngId = paquetePng.get("id").asLong();

        // También creamos paquetes con JPG y WEBP reales para validar soporte de los 3 formatos en flujo completo.
        JsonNode paqueteJpg = crearPaquetePublicado(
                "Valle Sagrado JPG", new BigDecimal("420.00"), fechaSalida, 10,
                List.of(psTransporteAId),
                "foto.jpg", MediaType.IMAGE_JPEG_VALUE, crearImagenReal("jpg"));
        JsonNode paqueteWebp = crearPaquetePublicado(
                "Laguna Humantay WEBP", new BigDecimal("350.00"), fechaSalida, 10,
                List.of(psGuiaAId),
                "laguna.webp", "image/webp", crearImagenReal("webp"));

        // El catálogo público lista los publicados y deduce exactamente 2 servicios únicos sin datos de proveedor.
        mockMvc.perform(get("/api/public/paquetes").param("buscar", "Aventura Cusco PNG"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].estado").value("PUBLICADO"));

        mockMvc.perform(get("/api/public/paquetes/" + paquetePngId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.servicios", hasSize(2)))
                .andExpect(jsonPath("$.servicios[0].nombre").isString())
                .andExpect(jsonPath("$.servicios[0].proveedor").doesNotExist())
                .andExpect(jsonPath("$.servicios[0].proveedorId").doesNotExist());

        // Las imágenes de paquetes PUBLICADO son visibles públicamente con su MIME real y cabeceras seguras.
        mockMvc.perform(get("/api/paquetes/" + paquetePngId + "/imagen"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/png"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "inline"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));

        mockMvc.perform(get("/api/paquetes/" + paqueteJpg.get("id").asLong() + "/imagen"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/jpeg"));

        mockMvc.perform(get("/api/paquetes/" + paqueteWebp.get("id").asLong() + "/imagen"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/webp"));

        // Al desactivar el paquete, desaparece del catálogo público y su imagen queda solo para ADMIN (404 visitante).
        cambiarEstadoPaqueteHttp(paquetePngId, "INACTIVO")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("INACTIVO"));

        mockMvc.perform(get("/api/public/paquetes").param("buscar", "Aventura Cusco PNG"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)));

        mockMvc.perform(get("/api/public/paquetes/" + paquetePngId))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/paquetes/" + paquetePngId + "/imagen"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/paquetes/" + paquetePngId + "/imagen")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCliente1))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/paquetes/" + paquetePngId + "/imagen")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/png"));
    }

    @Test
    void reservaValidaCongelaPrecioYReflejaCuposEnPaquetesYDisponibilidad() throws Exception {
        LocalDate fechaSalida = AHORA_INICIAL.toLocalDate().plusDays(10);
        BigDecimal precioInicial = new BigDecimal("500.00");
        JsonNode paquete = crearPaquetePublicado(
                "Paquete Cupos Compartidos", precioInicial, fechaSalida, 15,
                List.of(psTransporteAId), "p.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"));
        long paqueteId = paquete.get("id").asLong();
        long salidaId = paquete.get("salidas").get(0).get("id").asLong();

        // Cliente reserva 2 personas -> 201 y congela precio unitario y total.
        String respReserva = crearReservaHttp(tokenCliente1, salidaId, 2, precioInicial, "YAPE",
                "comp.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estadoReserva").value("PENDIENTE"))
                .andExpect(jsonPath("$.estadoPago").value("EN_REVISION"))
                .andExpect(jsonPath("$.precioUnitario").value(500.00))
                .andExpect(jsonPath("$.precioTotal").value(1000.00))
                .andReturn().getResponse().getContentAsString();
        long reservaId = jsonMapper.readTree(respReserva).get("id").asLong();

        // Incluso si cambiara el precio maestro en BD, la reserva conserva su precio congelado.
        new TransactionTemplate(transactionManager).executeWithoutResult(st -> {
            PaqueteTuristico entidad = paqueteRepository.findById(paqueteId).orElseThrow();
            entidad.setPrecio(new BigDecimal("650.00"));
            paqueteRepository.saveAndFlush(entidad);
        });

        mockMvc.perform(get("/api/reservas/" + reservaId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCliente1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.precioUnitario").value(500.00))
                .andExpect(jsonPath("$.precioTotal").value(1000.00));

        // Tanto el detalle público de Paquetes como DisponibilidadSalidaService reflejan 13 cupos disponibles.
        mockMvc.perform(get("/api/public/paquetes/" + paqueteId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.salidas[0].cuposTotales").value(15))
                .andExpect(jsonPath("$.salidas[0].cuposDisponibles").value(13))
                .andExpect(jsonPath("$.salidas[0].permiteReservar").value(true));

        DisponibilidadSalidaResponse disp = disponibilidadSalidaService.consultar(salidaId, AHORA_INICIAL);
        assertThat(disp.cuposTotales()).isEqualTo(15);
        assertThat(disp.cuposDisponibles()).isEqualTo(13);
        assertThat(disp.permiteReservar()).isTrue();
    }

    @Test
    void calculoMixtoOcupacionYExpiracionOrdinariaSinSchedulerYProcesarLimites() throws Exception {
        LocalDate fechaSalida = AHORA_INICIAL.toLocalDate().plusDays(12);
        BigDecimal precio = new BigDecimal("300.00");
        JsonNode paquete = crearPaquetePublicado(
                "Paquete Mixto", precio, fechaSalida, 15,
                List.of(psTransporteAId), "mix.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"));
        long paqueteId = paquete.get("id").asLong();
        long salidaId = paquete.get("salidas").get(0).get("id").asLong();

        // 1) 3 personas CONFIRMADA.
        long rConfirmada = crearReservaYExtraerId(tokenCliente1, salidaId, 3, precio);
        aprobarPagoHttp(rConfirmada, 1, "BCP_01", "REF-CONF-1", new BigDecimal("900.00"))
                .andExpect(status().isOk());

        // 2) 2 personas PENDIENTE.
        crearReservaYExtraerId(tokenCliente2, salidaId, 2, precio);

        // 3) 4 personas OBSERVADA vigente (plazo 24h hasta 2026-12-21T10:00:00).
        long rObservada = crearReservaYExtraerId(tokenCliente1, salidaId, 4, precio);
        observarPagoHttp(rObservada, 1, "Captura borrosa", false).andExpect(status().isOk());

        // Verificamos cálculo mixto: 15 - (3 + 2 + 4) = 6 cupos disponibles.
        mockMvc.perform(get("/api/public/paquetes/" + paqueteId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.salidas[0].cuposDisponibles").value(6));
        assertThat(disponibilidadSalidaService.consultar(salidaId, AHORA_INICIAL).cuposDisponibles()).isEqualTo(6);

        // Avanzamos el reloj exactamente al límite de 24h (antes de la salida, SIN correr scheduler).
        LocalDateTime limite24h = AHORA_INICIAL.plusHours(24);
        fijarAhora(limite24h);

        // Sin haber corrido scheduler, los 4 cupos de la OBSERVADA vencida ya se liberan (6 + 4 = 10 disponibles).
        mockMvc.perform(get("/api/public/paquetes/" + paqueteId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.salidas[0].cuposDisponibles").value(10));
        assertThat(disponibilidadSalidaService.consultar(salidaId, limite24h).cuposDisponibles()).isEqualTo(10);

        // Al ejecutar procesarLimites, la reserva pasa a VENCIDA con una única decisión VENCIMIENTO.
        reservaService.procesarLimites(rObservada);
        Reserva vencida = reservaRepository.findById(rObservada).orElseThrow();
        assertThat(vencida.getEstado()).isEqualTo(EstadoReserva.VENCIDA);
        List<ReservaDecision> decisiones = reservaDecisionRepository.findByReservaIdOrderByFechaAscIdAsc(rObservada);
        assertThat(decisiones).hasSize(1);
        assertThat(decisiones.get(0).getAccion()).isEqualTo(AccionReserva.VENCIMIENTO);

        mockMvc.perform(get("/api/reservas/" + rObservada)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCliente1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoReserva").value("VENCIDA"))
                .andExpect(jsonPath("$.resultadoCierre").value("CORRECCION_VENCIDA"));
    }

    @Test
    void observadaRetenidaOConPlazoIgualOMayorASalidaConservaCuposYPendienteRetieneAlLlegarSalida()
            throws Exception {
        // Fecha salida D = 2026-12-23 -> inicio día de salida = 2026-12-23T00:00:00.
        LocalDate fechaSalida = LocalDate.of(2026, 12, 23);
        BigDecimal precio = new BigDecimal("250.00");
        JsonNode paquete = crearPaquetePublicado(
                "Paquete Limite Salida", precio, fechaSalida, 15,
                List.of(psTransporteAId), "lim.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"));
        long paqueteId = paquete.get("id").asLong();
        long salidaId = paquete.get("salidas").get(0).get("id").asLong();

        // A) Reserva de 2 personas observada con retención manual -> conserva cupos incluso tras 24h.
        fijarAhora(LocalDateTime.of(2026, 12, 20, 10, 0, 0));
        long rRetenida = crearReservaYExtraerId(tokenCliente1, salidaId, 2, precio);
        observarPagoHttp(rRetenida, 1, "Sospecha de edición", true).andExpect(status().isOk());

        // B) Reserva de 3 personas observada exactamente 24h antes del inicio del día de salida (igualdad exacta: 2026-12-22T00:00:00 -> plazo = 2026-12-23T00:00:00).
        fijarAhora(LocalDateTime.of(2026, 12, 21, 12, 0, 0));
        long rIgualdadExacta = crearReservaYExtraerId(tokenCliente1, salidaId, 3, precio);
        long rPendiente = crearReservaYExtraerId(tokenCliente2, salidaId, 4, precio);
        fijarAhora(LocalDateTime.of(2026, 12, 22, 0, 0, 0));
        observarPagoHttp(rIgualdadExacta, 1, "Comprobante incompleto", false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fechaVencimientoCorreccion").value("2026-12-23T00:00:00"));

        // C) Reserva de 1 persona creada en D-2 y observada en D-1 a menos de 24h de la salida (plazo original > inicio salida).
        fijarAhora(LocalDateTime.of(2026, 12, 21, 15, 0, 0));
        long rPlazoPosterior = crearReservaYExtraerId(tokenCliente2, salidaId, 1, precio);
        fijarAhora(LocalDateTime.of(2026, 12, 22, 10, 0, 0));
        observarPagoHttp(rPlazoPosterior, 1, "Número ilegible", false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fechaVencimientoCorreccion").value("2026-12-23T00:00:00"));
        assertThat(reservaRepository.findById(rPlazoPosterior).orElseThrow().getFechaVencimientoCorreccion())
                .isEqualTo(LocalDateTime.of(2026, 12, 23, 10, 0, 0));

        // Verificamos detalle cliente cuando plazo24h > limiteSalida: expone plazo recortado a 2026-12-23T00:00:00.
        mockMvc.perform(get("/api/reservas/" + rPlazoPosterior)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCliente2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fechaVencimientoCorreccion").value("2026-12-23T00:00:00"))
                .andExpect(jsonPath("$.permiteReenvio").value(true));

        // Al llegar la fecha de salida (2026-12-23T00:00:00), TODAS conservan sus cupos: 15 - (2 + 3 + 4 + 1) = 5.
        LocalDateTime inicioSalida = fechaSalida.atStartOfDay();
        fijarAhora(inicioSalida);
        mockMvc.perform(get("/api/paquetes/" + paqueteId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.salidas[0].cuposDisponibles").value(5));
        assertThat(disponibilidadSalidaService.consultar(salidaId, inicioSalida).cuposDisponibles()).isEqualTo(5);

        // Al correr procesarLimites al inicio de salida, rIgualdadExacta, rPlazoPosterior y rPendiente quedan retenidas.
        reservaService.procesarLimites(rIgualdadExacta);
        reservaService.procesarLimites(rPlazoPosterior);
        reservaService.procesarLimites(rPendiente);

        Reserva igualActualizada = reservaRepository.findById(rIgualdadExacta).orElseThrow();
        Reserva posteriorActualizada = reservaRepository.findById(rPlazoPosterior).orElseThrow();
        Reserva pendienteActualizada = reservaRepository.findById(rPendiente).orElseThrow();

        assertThat(igualActualizada.getEstado()).isEqualTo(EstadoReserva.OBSERVADA);
        assertThat(igualActualizada.isRequiereRevisionManual()).isTrue();
        assertThat(igualActualizada.getFechaVencimientoCorreccion()).isNull();

        assertThat(posteriorActualizada.getEstado()).isEqualTo(EstadoReserva.OBSERVADA);
        assertThat(posteriorActualizada.isRequiereRevisionManual()).isTrue();

        assertThat(pendienteActualizada.getEstado()).isEqualTo(EstadoReserva.PENDIENTE);
        assertThat(pendienteActualizada.isRequiereRevisionManual()).isTrue();
        assertThat(reservaDecisionRepository.findByReservaIdOrderByFechaAscIdAsc(rPendiente))
                .extracting(ReservaDecision::getAccion)
                .containsExactly(AccionReserva.RETENCION);
    }

    @Test
    void desactivarPaqueteBloqueaNuevasReservasPeroPermiteContinuarReservasPrevias() throws Exception {
        LocalDate fechaSalida = AHORA_INICIAL.toLocalDate().plusDays(10);
        BigDecimal precio = new BigDecimal("400.00");
        JsonNode paquete = crearPaquetePublicado(
                "Paquete Desactivable", precio, fechaSalida, 10,
                List.of(psTransporteAId), "des.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"));
        long paqueteId = paquete.get("id").asLong();
        long salidaId = paquete.get("salidas").get(0).get("id").asLong();

        // Se crea una reserva previa mientras el paquete está PUBLICADO.
        long reservaPreviaId = crearReservaYExtraerId(tokenCliente1, salidaId, 2, precio);

        // Admin desactiva el paquete (PUBLICADO -> INACTIVO).
        cambiarEstadoPaqueteHttp(paqueteId, "INACTIVO")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("INACTIVO"));

        // Nuevas reservas sobre la salida quedan bloqueadas con 409 SALIDA_NO_ELEGIBLE.
        crearReservaHttp(tokenCliente2, salidaId, 1, precio, "YAPE",
                "nuevo.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("SALIDA_NO_ELEGIBLE"));

        // Sin embargo, la reserva previa puede observarse, reenviarse y aprobarse normalmente.
        observarPagoHttp(reservaPreviaId, 1, "Foto cortada", false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoReserva").value("OBSERVADA"));

        reenviarComprobanteHttp(tokenCliente1, reservaPreviaId, "PLIN",
                "v2.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoReserva").value("PENDIENTE"))
                .andExpect(jsonPath("$.numeroVersion").value(2));

        aprobarPagoHttp(reservaPreviaId, 2, "INTERBANK_01", "IBK-PREV-1", new BigDecimal("800.00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoReserva").value("CONFIRMADA"))
                .andExpect(jsonPath("$.estadoPago").value("APROBADO"));
    }

    private long crearReservaYExtraerId(String token, long salidaId, int personas, BigDecimal precio) throws Exception {
        String resp = crearReservaHttp(token, salidaId, personas, precio, "YAPE",
                "comp.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return jsonMapper.readTree(resp).get("id").asLong();
    }
}
