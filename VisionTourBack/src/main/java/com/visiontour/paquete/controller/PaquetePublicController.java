package com.visiontour.paquete.controller;

import com.visiontour.paquete.dto.PaqueteDetallePublicoResponse;
import com.visiontour.paquete.dto.PaquetePublicoFiltroRequest;
import com.visiontour.paquete.dto.PaquetesPaginaResponse;
import com.visiontour.paquete.service.PaqueteService;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controlador REST público para explorar paquetes publicados y su disponibilidad real.
 */
@RestController
@RequestMapping("/api/public/paquetes")
@RequiredArgsConstructor
public class PaquetePublicController {

    private final PaqueteService paqueteService;

    @GetMapping
    public PaquetesPaginaResponse listarPublicados(
            @RequestParam(required = false) String buscar,
            @RequestParam(required = false) Long destinoId,
            @RequestParam(required = false) BigDecimal precioMin,
            @RequestParam(required = false) BigDecimal precioMax,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return paqueteService.listarPublicados(
                new PaquetePublicoFiltroRequest(buscar, destinoId, precioMin, precioMax, page, size));
    }

    @GetMapping("/{id}")
    public PaqueteDetallePublicoResponse obtenerDetallePublicado(@PathVariable @Positive Long id) {
        return paqueteService.obtenerDetallePublicado(id);
    }
}
