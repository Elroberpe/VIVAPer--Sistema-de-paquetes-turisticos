package com.visiontour.sprint2;

import com.visiontour.pago.entity.Pago;
import com.visiontour.pago.entity.PagoComprobante;
import com.visiontour.pago.enums.EstadoComprobante;
import com.visiontour.reserva.entity.ReservaDecision;
import com.visiontour.reserva.enums.AccionReserva;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas integradas E2E de plazos límite D-2/D-1, conflictos 409, ciclo completo de observación/reenvío,
 * segundo rechazo con retención automática y resoluciones excepcionales CONFIRMAR / CANCELAR_SIN_ABONO.
 */
class Sprint2FlujosPagoYConflictosE2ETests extends Sprint2E2EBase {

    @Test
    void plazoReservaDiaDMenos2PermitidoYDMemnos1RechazadoCon409() throws Exception {
        // Fecha de salida D = 2026-12-25.
        LocalDate fechaSalida = LocalDate.of(2026, 12, 25);
        BigDecimal precio = new BigDecimal("350.00");
        JsonNode paquete = crearPaquetePublicado(
                "Paquete Plazo D-2", precio, fechaSalida, 10,
                List.of(psTransporteAId), "plazo.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"));
        long salidaId = paquete.get("salidas").get(0).get("id").asLong();

        // D-2 a las 23:59:00 Lima aún está permitido -> 201.
        fijarAhora(LocalDateTime.of(2026, 12, 23, 23, 59, 0));
        crearReservaHttp(tokenCliente1, salidaId, 1, precio, "YAPE",
                "d2.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"))
                .andExpect(status().isCreated());
        assertThat(contarArchivos(dirPagos)).isEqualTo(1L);

        // D-1 a las 00:00:00 Lima ya está cerrado -> 409 PLAZO_RESERVA_CERRADO y sin huérfanos.
        fijarAhora(LocalDateTime.of(2026, 12, 24, 0, 0, 0));
        crearReservaHttp(tokenCliente2, salidaId, 1, precio, "YAPE",
                "d1.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("PLAZO_RESERVA_CERRADO"));

        assertThat(reservaRepository.count()).isEqualTo(1L);
        assertThat(contarArchivos(dirPagos)).isEqualTo(1L);
    }

    @Test
    void conflictos409PrecioCambiadoCuposInsuficientesAbonoReutilizadoYVersionIncompatible() throws Exception {
        LocalDate fechaSalida = AHORA_INICIAL.toLocalDate().plusDays(10);
        BigDecimal precio = new BigDecimal("400.00");
        JsonNode paquete = crearPaquetePublicado(
                "Paquete Conflictos", precio, fechaSalida, 5,
                List.of(psTransporteAId), "conf.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"));
        long salidaId = paquete.get("salidas").get(0).get("id").asLong();

        // 1) Precio consultado distinto al vigente -> 409 PRECIO_CAMBIADO, sin reserva, pago ni archivo huérfano.
        crearReservaHttp(tokenCliente1, salidaId, 2, new BigDecimal("350.00"), "YAPE",
                "precio.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("PRECIO_CAMBIADO"));
        assertThat(reservaRepository.count()).isZero();
        assertThat(pagoRepository.count()).isZero();
        assertThat(contarArchivos(dirPagos)).isZero();

        // 2) Cupos insuficientes (pide 6 sobre 5 totales) -> 409 CUPOS_INSUFICIENTES, sin registros ni archivo huérfano.
        crearReservaHttp(tokenCliente1, salidaId, 6, precio, "YAPE",
                "cupos.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CUPOS_INSUFICIENTES"));
        assertThat(reservaRepository.count()).isZero();
        assertThat(pagoRepository.count()).isZero();
        assertThat(contarArchivos(dirPagos)).isZero();

        // 3) Creamos dos reservas válidas (2 + 2 personas).
        long r1 = crearReservaId(tokenCliente1, salidaId, 2, precio, "YAPE");
        long r2 = crearReservaId(tokenCliente2, salidaId, 2, precio, "PLIN");

        // Aprobamos r1 con movimiento BCP_01 / "00123 45" -> CONFIRMADA / APROBADO.
        aprobarPagoHttp(r1, 1, "BCP_01", "00123 45", new BigDecimal("800.00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoReserva").value("CONFIRMADA"))
                .andExpect(jsonPath("$.estadoPago").value("APROBADO"));

        // Intentar aprobar r2 con la misma cuenta y referencia (incluso con espacios extra) -> 409 ABONO_REUTILIZADO.
        aprobarPagoHttp(r2, 1, "BCP_01", "  00123   45 ", new BigDecimal("800.00"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("ABONO_REUTILIZADO"));

        // 4) Observamos y reenviamos r2 para generar versión 2; luego intentamos aprobar enviando numeroVersion=1 -> 409.
        observarPagoHttp(r2, 1, "Captura recortada", false).andExpect(status().isOk());
        reenviarComprobanteHttp(tokenCliente2, r2, "TRANSFERENCIA",
                "v2.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numeroVersion").value(2));

        aprobarPagoHttp(r2, 1, "INTERBANK_01", "IBK-UNICO-99", new BigDecimal("800.00"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("VERSION_COMPROBANTE_INCOMPATIBLE"));
    }

    @Test
    void cicloCompletoObservacionReenvioSegundoRechazoYResolucionConfirmar() throws Exception {
        LocalDate fechaSalida = AHORA_INICIAL.toLocalDate().plusDays(10);
        BigDecimal precio = new BigDecimal("500.00");
        JsonNode paquete = crearPaquetePublicado(
                "Paquete Ciclo Completo", precio, fechaSalida, 10,
                List.of(psTransporteAId), "ciclo.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"));
        long salidaId = paquete.get("salidas").get(0).get("id").asLong();

        long reservaId = crearReservaId(tokenCliente1, salidaId, 2, precio, "YAPE");

        // 1) Primera observación: v1 -> OBSERVADA / RECHAZADO con plazo 24h.
        LocalDateTime tObs1 = AHORA_INICIAL.plusHours(1);
        fijarAhora(tObs1);
        observarPagoHttp(reservaId, 1, "No se distingue el número de operación", false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoReserva").value("OBSERVADA"))
                .andExpect(jsonPath("$.estadoPago").value("RECHAZADO"))
                .andExpect(jsonPath("$.numeroVersion").value(1))
                .andExpect(jsonPath("$.fechaVencimientoCorreccion")
                        .value(tObs1.plusHours(24).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)))
                .andExpect(jsonPath("$.requiereRevisionManual").value(false));

        // 2) Reenvío v2 con método distinto (PLIN) -> PENDIENTE / EN_REVISION, reenvioUtilizado=true, conserva v1.
        LocalDateTime tReenvio = tObs1.plusHours(2);
        fijarAhora(tReenvio);
        reenviarComprobanteHttp(tokenCliente1, reservaId, "PLIN",
                "v2.jpg", MediaType.IMAGE_JPEG_VALUE, crearImagenReal("jpg"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoReserva").value("PENDIENTE"))
                .andExpect(jsonPath("$.estadoPago").value("EN_REVISION"))
                .andExpect(jsonPath("$.metodoPago").value("PLIN"))
                .andExpect(jsonPath("$.numeroVersion").value(2))
                .andExpect(jsonPath("$.reenvioUtilizado").value(true))
                .andExpect(jsonPath("$.permiteReenvio").value(false));

        // ADMIN puede consultar tanto v1 como v2 en /comprobante.
        mockMvc.perform(get("/api/reservas/" + reservaId + "/comprobante")
                        .param("numeroVersion", "1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdmin))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/reservas/" + reservaId + "/comprobante")
                        .param("numeroVersion", "2")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdmin))
                .andExpect(status().isOk());

        // Segundo intento de reenvío -> 409.
        reenviarComprobanteHttp(tokenCliente1, reservaId, "YAPE",
                "v3.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"))
                .andExpect(status().isConflict());

        // 3) Segundo rechazo: observar v2 activa retención automática (requiereRevisionManual=true), sin nuevo plazo.
        LocalDateTime tObs2 = tReenvio.plusHours(1);
        fijarAhora(tObs2);
        observarPagoHttp(reservaId, 2, "Monto incompleto en segundo voucher", false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoReserva").value("OBSERVADA"))
                .andExpect(jsonPath("$.estadoPago").value("RECHAZADO"))
                .andExpect(jsonPath("$.numeroVersion").value(2))
                .andExpect(jsonPath("$.fechaVencimientoCorreccion").doesNotExist())
                .andExpect(jsonPath("$.requiereRevisionManual").value(true))
                .andExpect(jsonPath("$.permiteReenvio").value(false));

        // Incluso estando OBSERVADA tras segundo rechazo, no permite un segundo reenvío -> 409.
        reenviarComprobanteHttp(tokenCliente1, reservaId, "YAPE",
                "v3.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"))
                .andExpect(status().isConflict());

        // 4) Resolución excepcional CONFIRMAR antes de la salida con movimiento único.
        LocalDateTime tResolucion = tObs2.plusHours(3);
        fijarAhora(tResolucion);
        resolverPagoHttp(reservaId, "CONFIRMAR", 2, "Abono verificado en extracto bancario",
                "BCP_01", "BCP-EXC-777", new BigDecimal("1000.00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoReserva").value("CONFIRMADA"))
                .andExpect(jsonPath("$.estadoPago").value("APROBADO"))
                .andExpect(jsonPath("$.requiereRevisionManual").value(false));

        // Verificamos que en pago_comprobantes v2 conserva su primera revisión (revisadoPor, fechaRevision y motivoRechazo)
        // y que en reserva_decisiones quedaron registradas RETENCION y CONFIRMACION.
        Pago pago = pagoRepository.findByReservaId(reservaId).orElseThrow();
        List<PagoComprobante> versiones = pagoComprobanteRepository.findByPagoIdOrderByNumeroVersionAsc(pago.getId());
        assertThat(versiones).hasSize(2);
        assertThat(versiones.get(0).getEstado()).isEqualTo(EstadoComprobante.RECHAZADO);
        assertThat(versiones.get(1).getEstado()).isEqualTo(EstadoComprobante.APROBADO);
        assertThat(versiones.get(1).getRevisadoPor()).isEqualTo(adminId);
        assertThat(versiones.get(1).getFechaRevision()).isEqualTo(tObs2);
        assertThat(versiones.get(1).getMotivoRechazo()).isEqualTo("Monto incompleto en segundo voucher");

        List<ReservaDecision> decisiones = reservaDecisionRepository.findByReservaIdOrderByFechaAscIdAsc(reservaId);
        assertThat(decisiones)
                .extracting(ReservaDecision::getAccion)
                .containsExactly(AccionReserva.RETENCION, AccionReserva.CONFIRMACION);
    }

    @Test
    void resolverCancelarSinAbonoEnPendienteRetenidaLiberaCuposYExponeMotivoPublicoFijo() throws Exception {
        LocalDate fechaSalida = AHORA_INICIAL.toLocalDate().plusDays(10);
        BigDecimal precio = new BigDecimal("300.00");
        JsonNode paquete = crearPaquetePublicado(
                "Paquete Cancelar Sin Abono", precio, fechaSalida, 5,
                List.of(psTransporteAId), "canc.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"));
        long paqueteId = paquete.get("id").asLong();
        long salidaId = paquete.get("salidas").get(0).get("id").asLong();

        long reservaId = crearReservaId(tokenCliente1, salidaId, 3, precio, "YAPE");

        // Mientras está PENDIENTE, ocupa 3 cupos (quedan 2 disponibles).
        assertThat(disponibilidadSalidaService.consultar(salidaId, AHORA_INICIAL).cuposDisponibles()).isEqualTo(2);

        // Admin retiene manualmente la reserva PENDIENTE.
        retenerReservaHttp(reservaId, "Verificación manual con área contable")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoReserva").value("PENDIENTE"))
                .andExpect(jsonPath("$.requiereRevisionManual").value(true));

        // Resuelve CANCELAR_SIN_ABONO con motivo interno administrativo.
        resolverPagoHttp(reservaId, "CANCELAR_SIN_ABONO", 1, "No figura ingreso en estado de cuenta",
                null, null, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoReserva").value("CANCELADA"))
                .andExpect(jsonPath("$.estadoPago").value("RECHAZADO"));

        // Libera los 3 cupos inmediatamente (vuelve a 5 disponibles).
        mockMvc.perform(get("/api/public/paquetes/" + paqueteId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.salidas[0].cuposDisponibles").value(5));
        assertThat(disponibilidadSalidaService.consultar(salidaId, AHORA_INICIAL).cuposDisponibles()).isEqualTo(5);

        // El cliente ve resultadoCierre=SIN_ABONO, detalleAdministrativo=null y el motivo público fijo (no el interno).
        mockMvc.perform(get("/api/reservas/" + reservaId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCliente1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoReserva").value("CANCELADA"))
                .andExpect(jsonPath("$.resultadoCierre").value("SIN_ABONO"))
                .andExpect(jsonPath("$.motivoObservacion").value("No se verificó ningún abono correspondiente a la reserva"))
                .andExpect(jsonPath("$.detalleAdministrativo").doesNotExist());

        // El administrador sí visualiza ambas decisiones (RETENCION + CANCELACION con su motivo interno).
        mockMvc.perform(get("/api/reservas/" + reservaId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.detalleAdministrativo.decisiones.length()").value(2))
                .andExpect(jsonPath("$.detalleAdministrativo.decisiones[1].accion").value("CANCELACION"))
                .andExpect(jsonPath("$.detalleAdministrativo.decisiones[1].motivo")
                        .value("No figura ingreso en estado de cuenta"));
    }

    private long crearReservaId(String token, long salidaId, int personas, BigDecimal precio, String metodo)
            throws Exception {
        String resp = crearReservaHttp(token, salidaId, personas, precio, metodo,
                "comp.png", MediaType.IMAGE_PNG_VALUE, crearImagenReal("png"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return jsonMapper.readTree(resp).get("id").asLong();
    }
}
