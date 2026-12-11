package com.visiontour.reserva.controller;

import com.visiontour.reserva.dto.CancelacionReservaResponse;
import com.visiontour.reserva.dto.CancelarReservaRequest;
import com.visiontour.security.SecurityUtils;
import com.visiontour.workflow.ReservaCancelacionWorkflowService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controlador REST dedicado a la cancelación administrativa de reservas (#7).
 * Separado de ReservaController para mantener bajo acoplamiento y evitar conflictos con otros módulos.
 */
@RestController
@RequestMapping("/api/reservas")
@Validated
public class ReservaCancelacionController {

    private final ReservaCancelacionWorkflowService cancelacionWorkflowService;

    public ReservaCancelacionController(ReservaCancelacionWorkflowService cancelacionWorkflowService) {
        this.cancelacionWorkflowService = cancelacionWorkflowService;
    }

    @PatchMapping("/{id}/cancelar")
    @PreAuthorize("hasRole('ADMIN')")
    public CancelacionReservaResponse cancelar(
            Authentication authentication,
            @PathVariable @Positive Long id,
            @Valid @RequestBody CancelarReservaRequest datos) {
        Long adminId = SecurityUtils.obtenerActorId(authentication);
        return cancelacionWorkflowService.cancelar(id, adminId, datos);
    }
}
