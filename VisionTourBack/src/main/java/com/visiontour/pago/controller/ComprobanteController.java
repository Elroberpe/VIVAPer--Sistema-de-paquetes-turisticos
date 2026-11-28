package com.visiontour.pago.controller;

import com.visiontour.pago.dto.ComprobanteArchivoResponse;
import com.visiontour.pago.dto.PagoRevisionResponse;
import com.visiontour.pago.enums.MetodoPago;
import com.visiontour.pago.service.ComprobanteConsultaService;
import com.visiontour.security.SecurityUtils;
import com.visiontour.workflow.ReservaPagoWorkflowService;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Controlador para consultar el comprobante binario privado y reenviar una nueva versión.
 */
@RestController
@RequestMapping("/api/reservas")
@RequiredArgsConstructor
public class ComprobanteController {

    private final ComprobanteConsultaService comprobanteConsultaService;
    private final ReservaPagoWorkflowService workflowService;

    // Sirve la imagen privada del comprobante con cabeceras seguras y sin almacenamiento en caché.
    @GetMapping("/{id}/comprobante")
    @PreAuthorize("hasAnyRole('CLIENTE', 'ADMIN')")
    public ResponseEntity<Resource> obtenerComprobante(
            @PathVariable @Positive Long id,
            @RequestParam(required = false) Integer numeroVersion,
            Authentication authentication) {
        Long actorId = SecurityUtils.obtenerActorId(authentication);
        boolean esAdmin = SecurityUtils.esAdmin(authentication);

        ComprobanteArchivoResponse respuesta =
                comprobanteConsultaService.obtener(id, actorId, esAdmin, numeroVersion);

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(respuesta.tipoMime()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(respuesta.archivo());
    }

    // Permite al cliente propietario reenviar un único comprobante tras una observación vigente.
    @PutMapping(value = "/{id}/comprobante", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('CLIENTE')")
    public PagoRevisionResponse reenviarComprobante(
            @PathVariable @Positive Long id,
            @RequestParam("metodoPago") @NotNull MetodoPago metodoPago,
            @RequestPart("comprobante") MultipartFile comprobante,
            Authentication authentication) {
        Long clienteId = SecurityUtils.obtenerActorId(authentication);
        return workflowService.reenviar(id, clienteId, metodoPago, comprobante);
    }
}
