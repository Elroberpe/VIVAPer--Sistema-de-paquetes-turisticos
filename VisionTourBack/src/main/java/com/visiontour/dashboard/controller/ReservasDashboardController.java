package com.visiontour.dashboard.controller;

import com.visiontour.dashboard.dto.ReservasPendientesRevisionResponse;
import com.visiontour.dashboard.dto.ReservasPorMesResponse;
import com.visiontour.dashboard.service.ReservasDashboardService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/dashboard")
@PreAuthorize("hasRole('ADMIN')")
public class ReservasDashboardController {

    private final ReservasDashboardService service;

    public ReservasDashboardController(ReservasDashboardService service) {
        this.service = service;
    }

    @GetMapping("/reservas-por-mes")
    public ReservasPorMesResponse obtenerReservasPorMes(@RequestParam int anio) {
        return service.obtenerReservasPorMes(anio);
    }

    @GetMapping("/reservas-pendientes-revision")
    public ReservasPendientesRevisionResponse obtenerReservasPendientesRevision() {
        return service.obtenerReservasPendientesRevision();
    }
}