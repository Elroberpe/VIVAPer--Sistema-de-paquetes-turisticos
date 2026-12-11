package com.visiontour.reserva.controller;

import com.visiontour.reserva.dto.CrearReservaRequest;
import com.visiontour.reserva.dto.ReservaDetalleResponse;
import com.visiontour.reserva.dto.ReservasPaginaResponse;
import com.visiontour.reserva.dto.RetenerReservaRequest;
import com.visiontour.reserva.enums.EstadoReserva;
import com.visiontour.reserva.service.ReservaConsultaService;
import com.visiontour.reserva.service.ReservaRetencionService;
import com.visiontour.security.SecurityUtils;
import com.visiontour.workflow.ReservaPagoWorkflowService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import com.visiontour.devolucion.enums.EstadoDevolucion;

/**
 * Controlador REST del módulo de Reservas: creación, listados paginados, detalle y retención administrativa.
 */
@RestController
@RequestMapping("/api/reservas")
public class ReservaController {

    private final ReservaPagoWorkflowService workflowService;
    private final ReservaConsultaService consultaService;
    private final ReservaRetencionService retencionService;

    public ReservaController(
            ReservaPagoWorkflowService workflowService,
            ReservaConsultaService consultaService,
            ReservaRetencionService retencionService) {
        this.workflowService = workflowService;
        this.consultaService = consultaService;
        this.retencionService = retencionService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('CLIENTE')")
    public ResponseEntity<ReservaDetalleResponse> crear(
            Authentication authentication,
            @RequestPart("datos") @Valid CrearReservaRequest datos,
            @RequestPart("comprobante") MultipartFile comprobante) {
        Long clienteId = SecurityUtils.obtenerActorId(authentication);
        ReservaDetalleResponse detalle = workflowService.crear(clienteId, datos, comprobante);
        return ResponseEntity.created(URI.create("/api/reservas/" + detalle.id())).body(detalle);
    }

    @GetMapping("/mis-reservas")
    @PreAuthorize("hasRole('CLIENTE')")
    public ReservasPaginaResponse listarPropias(
            Authentication authentication,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size) {
        Long clienteId = SecurityUtils.obtenerActorId(authentication);
        return consultaService.listarPropias(clienteId, page, size);
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ReservasPaginaResponse listarAdministracion(
            Authentication authentication,
            @RequestParam(required = false) EstadoReserva estado,
            @RequestParam(required = false) EstadoDevolucion estadoDevolucion,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size
    ) {
        Long adminId = SecurityUtils.obtenerActorId(authentication);

        return consultaService.listarAdministracion(
                adminId, estado, estadoDevolucion, page, size
        );
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('CLIENTE', 'ADMIN')")
    public ReservaDetalleResponse obtenerDetalle(
            Authentication authentication,
            @PathVariable @Positive Long id) {
        Long actorId = SecurityUtils.obtenerActorId(authentication);
        boolean esAdmin = SecurityUtils.esAdmin(authentication);
        return consultaService.obtenerDetalle(id, actorId, esAdmin);
    }

    @PatchMapping("/{id}/retener")
    @PreAuthorize("hasRole('ADMIN')")
    public ReservaDetalleResponse retener(
            Authentication authentication,
            @PathVariable @Positive Long id,
            @Valid @RequestBody RetenerReservaRequest datos) {
        Long adminId = SecurityUtils.obtenerActorId(authentication);
        return retencionService.retener(id, adminId, datos);
    }
}
