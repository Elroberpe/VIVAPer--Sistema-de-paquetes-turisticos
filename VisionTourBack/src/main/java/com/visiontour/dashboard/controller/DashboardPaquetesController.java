package com.visiontour.dashboard.controller;

import com.visiontour.dashboard.dto.PaquetesMasSolicitadosResponse;
import com.visiontour.dashboard.service.DashboardPaquetesService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/dashboard")
@PreAuthorize("hasRole('ADMIN')")
public class DashboardPaquetesController {

    private final DashboardPaquetesService service;

    public DashboardPaquetesController(
            DashboardPaquetesService service) {
        this.service = service;
    }

    @GetMapping("/paquetes-mas-solicitados")
    public PaquetesMasSolicitadosResponse obtenerPaquetesMasSolicitados(
            @RequestParam int anio,
            @RequestParam int mes) {
        return service.obtenerPaquetesMasSolicitados(anio, mes);
    }
}
