package com.visiontour.dashboard.controller;

import com.visiontour.dashboard.dto.DestinosMasSolicitadosResponse;
import com.visiontour.dashboard.service.DashboardDestinosService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/dashboard")
@PreAuthorize("hasRole('ADMIN')")
public class DashboardDestinosController {

    private final DashboardDestinosService service;

    public DashboardDestinosController(
            DashboardDestinosService service) {
        this.service = service;
    }

    @GetMapping("/destinos-mas-solicitados")
    public DestinosMasSolicitadosResponse obtenerDestinosMasSolicitados(
            @RequestParam int anio,
            @RequestParam int mes) {
        return service.obtenerDestinosMasSolicitados(anio, mes);
    }
}
