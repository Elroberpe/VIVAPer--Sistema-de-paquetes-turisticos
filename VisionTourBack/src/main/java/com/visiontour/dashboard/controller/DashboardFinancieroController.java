package com.visiontour.dashboard.controller;

import com.visiontour.dashboard.dto.EgresosDevolucionesResponse;
import com.visiontour.dashboard.dto.IngresosConfirmadosResponse;
import com.visiontour.dashboard.service.DashboardFinancieroService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/dashboard")
@PreAuthorize("hasRole('ADMIN')")
public class DashboardFinancieroController {

    private final DashboardFinancieroService service;

    public DashboardFinancieroController(
            DashboardFinancieroService service) {
        this.service = service;
    }

    @GetMapping("/ingresos-confirmados")
    public IngresosConfirmadosResponse obtenerIngresosConfirmados(
            @RequestParam int anio,
            @RequestParam int mes) {

        return service.obtenerIngresosConfirmados(anio, mes);
    }

    @GetMapping("/egresos-devoluciones")
    public EgresosDevolucionesResponse obtenerEgresosDevoluciones(
            @RequestParam int anio,
            @RequestParam int mes) {

        return service.obtenerEgresosDevoluciones(anio, mes);
    }
}