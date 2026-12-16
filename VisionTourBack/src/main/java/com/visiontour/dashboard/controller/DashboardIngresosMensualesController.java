package com.visiontour.dashboard.controller;

import com.visiontour.dashboard.dto.IngresosPorMesResponse;
import com.visiontour.dashboard.service.DashboardIngresosMensualesService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Expone el endpoint administrativo de ingresos confirmados agrupados por mes (HU-DG07).
 */
@RestController
@RequestMapping("/api/admin/dashboard")
@PreAuthorize("hasRole('ADMIN')")
public class DashboardIngresosMensualesController {

    private final DashboardIngresosMensualesService service;

    public DashboardIngresosMensualesController(
            DashboardIngresosMensualesService service) {
        this.service = service;
    }

    @GetMapping("/ingresos-por-mes")
    public IngresosPorMesResponse obtenerIngresosPorMes(
            @RequestParam int anio) {

        return service.obtenerIngresosPorMes(anio);
    }
}
