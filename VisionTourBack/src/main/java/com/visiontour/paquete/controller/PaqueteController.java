package com.visiontour.paquete.controller;

import com.visiontour.paquete.dto.ActualizarPaqueteRequest;
import com.visiontour.paquete.dto.CambiarEstadoPaqueteRequest;
import com.visiontour.paquete.dto.CrearPaqueteRequest;
import com.visiontour.paquete.dto.PaqueteDetalleResponse;
import com.visiontour.paquete.dto.PaqueteFiltroRequest;
import com.visiontour.paquete.dto.PaqueteImagenResponse;
import com.visiontour.paquete.dto.PaquetesPaginaResponse;
import com.visiontour.paquete.dto.ProveedorServicioDisponibleResponse;
import com.visiontour.paquete.dto.SalidaProgramadaRequest;
import com.visiontour.paquete.dto.SalidaProgramadaResponse;
import com.visiontour.paquete.enums.EstadoPaquete;
import com.visiontour.paquete.service.PaqueteService;
import com.visiontour.security.SecurityUtils;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import java.util.List;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Controlador REST administrativo para la gestión de paquetes turísticos y consulta controlada de imagen.
 */
@RestController
@RequestMapping("/api/paquetes")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class PaqueteController {

    private final PaqueteService paqueteService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<PaqueteDetalleResponse> crear(
            @RequestPart("datos") @Valid CrearPaqueteRequest datos,
            @RequestPart("imagen") MultipartFile imagen) {
        PaqueteDetalleResponse creado = paqueteService.crear(datos, imagen);
        return ResponseEntity
                .created(URI.create("/api/paquetes/" + creado.id()))
                .body(creado);
    }

    @PutMapping(value = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public PaqueteDetalleResponse actualizar(
            @PathVariable @Positive Long id,
            @RequestPart("datos") @Valid ActualizarPaqueteRequest datos,
            @RequestPart(value = "imagen", required = false) MultipartFile imagen) {
        return paqueteService.actualizar(id, datos, imagen);
    }

    @GetMapping
    public PaquetesPaginaResponse listar(
            @RequestParam(required = false) String buscar,
            @RequestParam(required = false) Long destinoId,
            @RequestParam(required = false) EstadoPaquete estado,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return paqueteService.listar(new PaqueteFiltroRequest(buscar, destinoId, estado, page, size));
    }

    @GetMapping("/proveedores-servicios")
    public List<ProveedorServicioDisponibleResponse> listarProveedoresServiciosActivos() {
        return paqueteService.listarProveedoresServiciosActivos();
    }

    @GetMapping("/{id}")
    public PaqueteDetalleResponse obtenerDetalle(@PathVariable @Positive Long id) {
        return paqueteService.obtenerDetalle(id);
    }

    @PatchMapping("/{id}/estado")
    public PaqueteDetalleResponse cambiarEstado(
            @PathVariable @Positive Long id,
            @Valid @RequestBody CambiarEstadoPaqueteRequest request) {
        return paqueteService.cambiarEstado(id, request);
    }

    @PostMapping("/{id}/salidas")
    public ResponseEntity<SalidaProgramadaResponse> agregarSalida(
            @PathVariable @Positive Long id,
            @Valid @RequestBody SalidaProgramadaRequest request) {
        SalidaProgramadaResponse salida = paqueteService.agregarSalida(id, request);
        return ResponseEntity
                .created(URI.create("/api/paquetes/" + id + "/salidas/" + salida.id()))
                .body(salida);
    }

    // Ruta de lectura pública para paquetes publicados, administrativa para cualquier estado y autorizada para clientes con reserva previa.
    @GetMapping("/{id}/imagen")
    @PreAuthorize("permitAll()")
    public ResponseEntity<Resource> obtenerImagen(
            @PathVariable @Positive Long id,
            Authentication authentication) {
        boolean esAdmin = SecurityUtils.esAdmin(authentication);
        Long actorId = SecurityUtils.obtenerActorIdOpcional(authentication);
        PaqueteImagenResponse imagen = paqueteService.obtenerImagen(id, actorId, esAdmin);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(imagen.tipoMime()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(imagen.archivo());
    }
}
