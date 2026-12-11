package com.visiontour.devolucion.controller;

import com.visiontour.devolucion.dto.CompletarDevolucionRequest;
import com.visiontour.devolucion.dto.DevolucionAdminResponse;
import com.visiontour.devolucion.service.DevolucionConsultaService;
import com.visiontour.pago.dto.ComprobanteArchivoResponse;
import com.visiontour.security.SecurityUtils;
import com.visiontour.workflow.ReservaPagoWorkflowService;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/reservas")
@RequiredArgsConstructor
public class DevolucionController {

    private final ReservaPagoWorkflowService workflowService;
    private final DevolucionConsultaService devolucionConsultaService;

    @PatchMapping(
            value = "/{id}/devolucion/completar",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    @PreAuthorize("hasRole('ADMIN')")
    public DevolucionAdminResponse completar(
            @PathVariable @Positive Long id,
            @Valid @RequestPart("datos") CompletarDevolucionRequest datos,
            @RequestPart("comprobante") MultipartFile comprobante,
            Authentication authentication
    ) {
        Long adminId = SecurityUtils.obtenerActorId(authentication);

        return workflowService.completarDevolucion(
                id, adminId, datos, comprobante
        );
    }

    @GetMapping("/{id}/devolucion/comprobante")
    @PreAuthorize("hasAnyRole('CLIENTE', 'ADMIN')")
    public ResponseEntity<Resource> obtenerComprobante(
            @PathVariable @Positive Long id,
            Authentication authentication
    ) {
        Long actorId = SecurityUtils.obtenerActorId(authentication);
        boolean esAdmin = SecurityUtils.esAdmin(authentication);

        ComprobanteArchivoResponse respuesta =
                devolucionConsultaService.obtenerComprobante(
                        id, actorId, esAdmin
                );

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(respuesta.tipoMime()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(respuesta.archivo());
    }
}