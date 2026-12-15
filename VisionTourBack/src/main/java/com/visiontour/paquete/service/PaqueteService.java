package com.visiontour.paquete.service;

import com.visiontour.paquete.dto.ActualizarPaqueteRequest;
import com.visiontour.paquete.dto.CambiarEstadoPaqueteRequest;
import com.visiontour.paquete.dto.CrearPaqueteRequest;
import com.visiontour.paquete.dto.PaqueteDetallePublicoResponse;
import com.visiontour.paquete.dto.PaqueteDetalleResponse;
import com.visiontour.paquete.dto.PaqueteFiltroRequest;
import com.visiontour.paquete.dto.PaqueteImagenResponse;
import com.visiontour.paquete.dto.PaquetePublicoFiltroRequest;
import com.visiontour.paquete.dto.PaquetesPaginaResponse;
import com.visiontour.paquete.dto.ProveedorServicioDisponibleResponse;
import com.visiontour.paquete.dto.SalidaProgramadaRequest;
import com.visiontour.paquete.dto.SalidaProgramadaResponse;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

/**
 * Contrato de servicio para la gestión administrativa y catálogo público de paquetes turísticos.
 */
public interface PaqueteService {

    PaqueteDetalleResponse crear(CrearPaqueteRequest datos, MultipartFile imagen);

    PaqueteDetalleResponse actualizar(Long id, ActualizarPaqueteRequest datos, MultipartFile imagen);

    PaquetesPaginaResponse listar(PaqueteFiltroRequest filtros);

    PaqueteDetalleResponse obtenerDetalle(Long paqueteId);

    PaqueteDetalleResponse cambiarEstado(Long paqueteId, CambiarEstadoPaqueteRequest datos);

    SalidaProgramadaResponse agregarSalida(Long paqueteId, SalidaProgramadaRequest datos);

    PaquetesPaginaResponse listarPublicados(PaquetePublicoFiltroRequest filtros);

    PaqueteDetallePublicoResponse obtenerDetallePublicado(Long paqueteId);

    PaqueteImagenResponse obtenerImagen(Long paqueteId, boolean esAdmin);

    PaqueteImagenResponse obtenerImagen(Long paqueteId, Long actorId, boolean esAdmin);

    List<ProveedorServicioDisponibleResponse> listarProveedoresServiciosActivos();
}
