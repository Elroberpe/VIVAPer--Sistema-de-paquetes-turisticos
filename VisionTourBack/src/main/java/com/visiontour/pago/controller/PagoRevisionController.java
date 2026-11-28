package com.visiontour.pago.controller;

import com.visiontour.pago.dto.AprobarPagoRequest;
import com.visiontour.pago.dto.ObservarPagoRequest;
import com.visiontour.pago.dto.PagoRevisionResponse;
import com.visiontour.pago.dto.ResolverPagoRequest;
import com.visiontour.security.SecurityUtils;
import com.visiontour.workflow.ReservaPagoWorkflowService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controlador administrativo para aprobar, observar o resolver pagos retenidos de reservas.
 */
@RestController
@RequestMapping("/api/reservas")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class PagoRevisionController {

    private final ReservaPagoWorkflowService workflowService;

    @PatchMapping("/{id}/aprobar")
    public PagoRevisionResponse aprobar(
            @PathVariable @Positive Long id,
            @Valid @RequestBody AprobarPagoRequest datos,
            Authentication authentication) {
        Long adminId = SecurityUtils.obtenerActorId(authentication);
        return workflowService.aprobar(id, adminId, datos);
    }

    @PatchMapping("/{id}/observar")
    public PagoRevisionResponse observar(
            @PathVariable @Positive Long id,
            @Valid @RequestBody ObservarPagoRequest datos,
            Authentication authentication) {
        Long adminId = SecurityUtils.obtenerActorId(authentication);
        return workflowService.observar(id, adminId, datos);
    }

    @PatchMapping("/{id}/resolver")
    public PagoRevisionResponse resolver(
            @PathVariable @Positive Long id,
            @Valid @RequestBody ResolverPagoRequest datos,
            Authentication authentication) {
        Long adminId = SecurityUtils.obtenerActorId(authentication);
        return workflowService.resolver(id, adminId, datos);
    }
}
