package com.visiontour.paquete.service.impl;

import com.visiontour.common.exception.ConflictoNegocioException;
import com.visiontour.common.exception.RecursoNoEncontradoException;
import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.destino.entity.Destino;
import com.visiontour.destino.repository.DestinoRepository;
import com.visiontour.paquete.dto.ActualizarPaqueteRequest;
import com.visiontour.paquete.dto.CambiarEstadoPaqueteRequest;
import com.visiontour.paquete.dto.CrearPaqueteRequest;
import com.visiontour.paquete.dto.ItinerarioDiaRequest;
import com.visiontour.paquete.dto.ItinerarioDiaResponse;
import com.visiontour.paquete.dto.PaqueteDetallePublicoResponse;
import com.visiontour.paquete.dto.PaqueteDetalleResponse;
import com.visiontour.paquete.dto.PaqueteFiltroRequest;
import com.visiontour.paquete.dto.PaqueteImagenResponse;
import com.visiontour.paquete.dto.PaquetePublicoFiltroRequest;
import com.visiontour.paquete.dto.PaqueteResumenResponse;
import com.visiontour.paquete.dto.PaqueteServicioRequest;
import com.visiontour.paquete.dto.PaqueteServicioResponse;
import com.visiontour.paquete.dto.PaquetesPaginaResponse;
import com.visiontour.paquete.dto.ProveedorServicioDisponibleResponse;
import com.visiontour.paquete.dto.SalidaProgramadaRequest;
import com.visiontour.paquete.dto.SalidaProgramadaResponse;
import com.visiontour.paquete.dto.ServicioIncluidoResponse;
import com.visiontour.paquete.entity.ItinerarioDia;
import com.visiontour.paquete.entity.PaqueteServicio;
import com.visiontour.paquete.entity.PaqueteTuristico;
import com.visiontour.paquete.entity.SalidaProgramada;
import com.visiontour.paquete.enums.EstadoPaquete;
import com.visiontour.paquete.enums.EstadoSalida;
import com.visiontour.paquete.port.PaqueteImagenStorage;
import com.visiontour.paquete.port.PaqueteReservasPort;
import com.visiontour.paquete.repository.ItinerarioRepository;
import com.visiontour.paquete.repository.PaqueteRepository;
import com.visiontour.paquete.repository.PaqueteServicioRepository;
import com.visiontour.paquete.repository.SalidaProgramadaRepository;
import com.visiontour.paquete.service.PaqueteService;
import com.visiontour.proveedor.entity.ProveedorServicio;
import com.visiontour.proveedor.repository.ProveedorServicioRepository;
import com.visiontour.reserva.dto.DisponibilidadSalidaResponse;
import com.visiontour.reserva.repository.ReservaRepository;
import com.visiontour.reserva.service.DisponibilidadSalidaService;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Implementación de las reglas de negocio, consultas y coordinación de disponibilidad de paquetes turísticos.
 */
@Service
@RequiredArgsConstructor
public class PaqueteServiceImpl implements PaqueteService {

    private static final int MAX_BYTES_TEXT_MYSQL = 65_535;
    private static final int MAX_DIGITOS_ENTEROS_PRECIO = 8;
    private static final Sort ORDEN_LISTADO_PAQUETES = Sort.by(
            Sort.Order.desc("fechaCreacion"),
            Sort.Order.desc("id")
    );

    private final PaqueteRepository paqueteRepository;
    private final PaqueteServicioRepository paqueteServicioRepository;
    private final ItinerarioRepository itinerarioRepository;
    private final SalidaProgramadaRepository salidaProgramadaRepository;
    private final DestinoRepository destinoRepository;
    private final ProveedorServicioRepository proveedorServicioRepository;
    private final PaqueteImagenStorage paqueteImagenStorageService;
    private final DisponibilidadSalidaService disponibilidadSalidaService;
    private final ReservaRepository reservaRepository;
    private final Clock clock;
    private final PaqueteReservasPort reservasPort;

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PaqueteDetalleResponse crear(CrearPaqueteRequest datos, MultipartFile imagen) {
        if (datos == null) {
            throw new SolicitudInvalidaException("Los datos del paquete son obligatorios.");
        }

        String nombre = validarTextoObligatorio(datos.nombre(), 150, "El nombre del paquete");
        String subtitulo = normalizarSubtitulo(datos.subtitulo());
        String descripcion = validarTextoLargoObligatorio(datos.descripcion(), "La descripción del paquete");
        validarPrecio(datos.precio(), false, "El precio del paquete");
        if (datos.duracionDias() == null || datos.duracionDias() < 1) {
            throw new SolicitudInvalidaException("La duración en días debe ser al menos 1.");
        }
        int duracionDias = datos.duracionDias();

        Destino destino = obtenerDestinoActivo(datos.destinoId());
        List<ProveedorServicio> asociaciones = validarAsociaciones(datos.servicios(), Set.of(), false);
        List<ItinerarioDiaRequest> itinerarioOrdenado = validarItinerarioCompleto(datos.itinerario(), duracionDias);

        LocalDateTime ahora = ahoraLima();
        List<SalidaProgramadaRequest> salidasOrdenadas = validarSalidasIniciales(datos.salidas(), ahora.toLocalDate());

        // La imagen se valida y persiste después de superar todas las reglas de negocio; si la BD falla, se compensa en rollback.
        String referenciaImagen = paqueteImagenStorageService.guardar(imagen);

        PaqueteTuristico paquete = new PaqueteTuristico();
        paquete.setDestino(destino);
        paquete.setNombre(nombre);
        paquete.setSubtitulo(subtitulo);
        paquete.setDescripcion(descripcion);
        paquete.setPrecio(datos.precio());
        paquete.setDuracionDias(duracionDias);
        paquete.setImagenPrincipal(referenciaImagen);
        paquete.setEstado(EstadoPaquete.PUBLICADO);
        paquete.setFechaCreacion(ahora);
        PaqueteTuristico guardado = paqueteRepository.saveAndFlush(paquete);

        List<PaqueteServicio> paqueteServicios = asociaciones.stream()
                .map(asociacion -> {
                    PaqueteServicio ps = new PaqueteServicio();
                    ps.setPaquete(guardado);
                    ps.setProveedorServicio(asociacion);
                    return ps;
                })
                .toList();
        List<PaqueteServicio> serviciosGuardados = paqueteServicioRepository.saveAll(paqueteServicios);

        List<ItinerarioDia> diasItinerario = itinerarioOrdenado.stream()
                .map(item -> {
                    ItinerarioDia dia = new ItinerarioDia();
                    dia.setPaquete(guardado);
                    dia.setNumeroDia(item.numeroDia());
                    dia.setDescripcion(item.descripcion().strip());
                    return dia;
                })
                .toList();
        List<ItinerarioDia> itinerarioGuardado = itinerarioRepository.saveAll(diasItinerario);

        List<SalidaProgramada> salidas = salidasOrdenadas.stream()
                .map(item -> {
                    SalidaProgramada salida = new SalidaProgramada();
                    salida.setPaquete(guardado);
                    salida.setFechaSalida(item.fechaSalida());
                    salida.setCuposTotales(item.cuposTotales());
                    salida.setEstado(EstadoSalida.DISPONIBLE);
                    return salida;
                })
                .toList();
        List<SalidaProgramada> salidasGuardadas = salidaProgramadaRepository.saveAllAndFlush(salidas);

        return construirDetalleAdmin(guardado, serviciosGuardados, itinerarioGuardado, salidasGuardadas, ahora, false);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PaquetesPaginaResponse listar(PaqueteFiltroRequest filtros) {
        String buscar = filtros == null ? null : filtros.buscar();
        Long destinoId = filtros == null ? null : filtros.destinoId();
        EstadoPaquete estado = filtros == null ? null : filtros.estado();
        Integer page = filtros == null ? null : filtros.page();
        Integer size = filtros == null ? null : filtros.size();

        validarDestinoIdOpcional(destinoId);
        PageRequest paginacion = crearPaginacion(page, size);

        Specification<PaqueteTuristico> especificacion = (root, query, cb) -> {
            List<Predicate> condiciones = new ArrayList<>();
            agregarFiltroBuscar(buscar, root, cb, condiciones);
            if (destinoId != null) {
                condiciones.add(cb.equal(root.get("destino").get("idDestino"), destinoId));
            }
            if (estado != null) {
                condiciones.add(cb.equal(root.get("estado"), estado));
            }
            return cb.and(condiciones.toArray(Predicate[]::new));
        };

        Page<PaqueteTuristico> resultado = paqueteRepository.findAll(especificacion, paginacion);
        return convertirAPaginaResponse(resultado);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PaqueteDetalleResponse actualizar(Long id, ActualizarPaqueteRequest datos, MultipartFile imagen) {
        validarIdPositivo(id, "El identificador del paquete");
        PaqueteTuristico paquete = paqueteRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("El paquete turístico no existe."));
        if (paquete.getEstado() != EstadoPaquete.PUBLICADO && paquete.getEstado() != EstadoPaquete.INACTIVO) {
            throw new ConflictoNegocioException("El estado del paquete no permite editarlo.");
        }
        if (datos == null || datos.duracionDias() == null || datos.duracionDias() < 1) {
            throw new SolicitudInvalidaException("La duración debe ser al menos un día.");
        }
        String nombre = validarTextoObligatorio(datos.nombre(), 150, "El nombre del paquete");
        String subtitulo = normalizarSubtitulo(datos.subtitulo());
        String descripcion = validarTextoLargoObligatorio(datos.descripcion(), "La descripción del paquete");
        validarPrecio(datos.precio(), false, "El precio del paquete");
        int duracion = datos.duracionDias();
        boolean tieneReservas = reservasPort.tieneReservas(id);
        if (duracion != paquete.getDuracionDias() && tieneReservas) {
            throw new ConflictoNegocioException("DURACION_NO_MODIFICABLE_CON_RESERVAS",
                    "No se puede cambiar la duración de un paquete que ya tiene reservas registradas.");
        }
        List<ItinerarioDiaRequest> dias = validarItinerarioCompleto(datos.itinerario(), duracion);
        List<PaqueteServicio> actuales = paqueteServicioRepository.findByPaqueteIdConDetalle(id);
        Set<Long> previas = new HashSet<>();
        actuales.forEach(ps -> previas.add(ps.getProveedorServicio().getId()));
        List<ProveedorServicio> seleccion = validarAsociaciones(datos.servicios(), previas, true);

        if (imagen != null && !imagen.isEmpty()) {
            String anterior = paquete.getImagenPrincipal();
            paquete.setImagenPrincipal(paqueteImagenStorageService.guardar(imagen));
            paqueteImagenStorageService.programarEliminacionTrasCommit(anterior);
        }
        paquete.setNombre(nombre);
        paquete.setSubtitulo(subtitulo);
        paquete.setDescripcion(descripcion);
        paquete.setPrecio(datos.precio());
        paquete.setDuracionDias(duracion);
        sincronizarServicios(paquete, actuales, seleccion, previas);
        sincronizarItinerario(paquete, dias);
        paqueteRepository.saveAndFlush(paquete);
        return construirDetalleAdmin(paquete, paqueteServicioRepository.findByPaqueteIdConDetalle(id),
                itinerarioRepository.findByPaqueteIdOrderByNumeroDiaAsc(id),
                salidaProgramadaRepository.findByPaqueteIdOrderByFechaSalidaAsc(id), ahoraLima(), tieneReservas);
    }

    private void sincronizarServicios(PaqueteTuristico paquete, List<PaqueteServicio> actuales,
            List<ProveedorServicio> seleccion, Set<Long> previas) {
        Set<Long> elegidas = new HashSet<>();
        seleccion.forEach(ps -> elegidas.add(ps.getId()));
        for (PaqueteServicio actual : actuales) {
            if (!elegidas.contains(actual.getProveedorServicio().getId())) {
                paqueteServicioRepository.delete(actual);
            }
        }
        for (ProveedorServicio servicio : seleccion) {
            if (!previas.contains(servicio.getId())) {
                PaqueteServicio nuevo = new PaqueteServicio();
                nuevo.setPaquete(paquete);
                nuevo.setProveedorServicio(servicio);
                paqueteServicioRepository.save(nuevo);
            }
        }
    }

    private void sincronizarItinerario(PaqueteTuristico paquete, List<ItinerarioDiaRequest> dias) {
        Map<Integer, ItinerarioDia> existentes = new HashMap<>();
        for (ItinerarioDia dia : itinerarioRepository.findByPaqueteIdOrderByNumeroDiaAsc(paquete.getId())) {
            existentes.put(dia.getNumeroDia(), dia);
        }
        for (ItinerarioDiaRequest item : dias) {
            ItinerarioDia dia = existentes.remove(item.numeroDia());
            if (dia == null) {
                dia = new ItinerarioDia();
                dia.setPaquete(paquete);
                dia.setNumeroDia(item.numeroDia());
            }
            dia.setDescripcion(item.descripcion().strip());
            itinerarioRepository.save(dia);
        }
        itinerarioRepository.deleteAll(existentes.values());
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PaqueteDetalleResponse obtenerDetalle(Long paqueteId) {
        validarIdPositivo(paqueteId, "El identificador del paquete");
        PaqueteTuristico paquete = paqueteRepository.findByIdConDestino(paqueteId)
                .orElseThrow(() -> new RecursoNoEncontradoException("El paquete turístico no existe."));

        LocalDateTime ahora = ahoraLima();
        List<PaqueteServicio> servicios = paqueteServicioRepository.findByPaqueteIdConDetalle(paqueteId);
        List<ItinerarioDia> itinerario = itinerarioRepository.findByPaqueteIdOrderByNumeroDiaAsc(paqueteId);
        List<SalidaProgramada> salidas = salidaProgramadaRepository.findByPaqueteIdOrderByFechaSalidaAsc(paqueteId);

        return construirDetalleAdmin(paquete, servicios, itinerario, salidas, ahora, reservasPort.tieneReservas(paqueteId));
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PaqueteDetalleResponse cambiarEstado(Long paqueteId, CambiarEstadoPaqueteRequest datos) {
        validarIdPositivo(paqueteId, "El identificador del paquete");
        if (datos == null || datos.estado() == null) {
            throw new SolicitudInvalidaException("El nuevo estado del paquete es obligatorio.");
        }

        // Bloquea el paquete antes de validar la transición para coordinar con Reservas y nuevas salidas.
        PaqueteTuristico paquete = paqueteRepository.findByIdForUpdate(paqueteId)
                .orElseThrow(() -> new RecursoNoEncontradoException("El paquete turístico no existe."));

        EstadoPaquete estadoActual = paquete.getEstado();
        EstadoPaquete estadoObjetivo = datos.estado();

        // Solo se habilitan las transiciones PUBLICADO <-> INACTIVO; BORRADOR permanece reservado.
        if (estadoObjetivo != EstadoPaquete.INACTIVO && estadoObjetivo != EstadoPaquete.PUBLICADO) {
            throw new ConflictoNegocioException("Solo se permite cambiar el estado del paquete a PUBLICADO o INACTIVO.");
        }
        if (estadoActual == estadoObjetivo) {
            throw new ConflictoNegocioException("El paquete ya se encuentra en estado " + estadoObjetivo + ".");
        }
        if (estadoObjetivo == EstadoPaquete.INACTIVO && estadoActual != EstadoPaquete.PUBLICADO) {
            throw new ConflictoNegocioException("Solo se pueden desactivar paquetes en estado PUBLICADO.");
        }
        if (estadoObjetivo == EstadoPaquete.PUBLICADO) {
            if (estadoActual != EstadoPaquete.INACTIVO) {
                throw new ConflictoNegocioException("Solo se pueden reactivar paquetes en estado INACTIVO.");
            }
            // Impide volver a publicar un paquete cuyo destino asociado está desactivado.
            if (paquete.getDestino() == null || !Boolean.TRUE.equals(paquete.getDestino().getEstado())) {
                throw new ConflictoNegocioException("No se puede activar un paquete cuyo destino está inactivo.");
            }
        }

        paquete.setEstado(estadoObjetivo);
        paqueteRepository.saveAndFlush(paquete);

        LocalDateTime ahora = ahoraLima();
        List<PaqueteServicio> servicios = paqueteServicioRepository.findByPaqueteIdConDetalle(paqueteId);
        List<ItinerarioDia> itinerario = itinerarioRepository.findByPaqueteIdOrderByNumeroDiaAsc(paqueteId);
        List<SalidaProgramada> salidas = salidaProgramadaRepository.findByPaqueteIdOrderByFechaSalidaAsc(paqueteId);

        return construirDetalleAdmin(paquete, servicios, itinerario, salidas, ahora, reservasPort.tieneReservas(paqueteId));
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public SalidaProgramadaResponse agregarSalida(Long paqueteId, SalidaProgramadaRequest datos) {
        validarIdPositivo(paqueteId, "El identificador del paquete");
        if (datos == null || datos.fechaSalida() == null) {
            throw new SolicitudInvalidaException("La fecha de salida es obligatoria.");
        }
        if (datos.cuposTotales() == null || datos.cuposTotales() <= 0) {
            throw new SolicitudInvalidaException("Los cupos totales deben ser mayores a cero.");
        }

        // Adquiere lock pesimista sobre el paquete antes de releer su estado, la fecha actual y registrar la salida.
        PaqueteTuristico paquete = paqueteRepository.findByIdForUpdate(paqueteId)
                .orElseThrow(() -> new RecursoNoEncontradoException("El paquete turístico no existe."));

        LocalDateTime ahora = ahoraLima();
        LocalDate fechaMinima = ahora.toLocalDate().plusDays(2);

        if (paquete.getEstado() != EstadoPaquete.PUBLICADO) {
            throw new ConflictoNegocioException("Solo se pueden agregar salidas a paquetes publicados.");
        }
        if (datos.fechaSalida().isBefore(fechaMinima)) {
            throw new SolicitudInvalidaException("La fecha de salida debe programarse desde " + fechaMinima + " en adelante.");
        }
        if (salidaProgramadaRepository.existsByPaqueteIdAndFechaSalida(paqueteId, datos.fechaSalida())) {
            throw new ConflictoNegocioException("Ya existe una salida programada para esa fecha en el paquete.");
        }

        SalidaProgramada nuevaSalida = new SalidaProgramada();
        nuevaSalida.setPaquete(paquete);
        nuevaSalida.setFechaSalida(datos.fechaSalida());
        nuevaSalida.setCuposTotales(datos.cuposTotales());
        nuevaSalida.setEstado(EstadoSalida.DISPONIBLE);
        SalidaProgramada guardada = salidaProgramadaRepository.saveAndFlush(nuevaSalida);

        return mapearSalidaConDisponibilidad(guardada, paquete.getDuracionDias(), ahora);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PaquetesPaginaResponse listarPublicados(PaquetePublicoFiltroRequest filtros) {
        String buscar = filtros == null ? null : filtros.buscar();
        Long destinoId = filtros == null ? null : filtros.destinoId();
        BigDecimal precioMin = filtros == null ? null : filtros.precioMin();
        BigDecimal precioMax = filtros == null ? null : filtros.precioMax();
        Integer page = filtros == null ? null : filtros.page();
        Integer size = filtros == null ? null : filtros.size();

        validarDestinoIdOpcional(destinoId);
        if (precioMin != null) {
            validarPrecio(precioMin, true, "El precio mínimo");
        }
        if (precioMax != null) {
            validarPrecio(precioMax, true, "El precio máximo");
        }
        if (precioMin != null && precioMax != null && precioMax.compareTo(precioMin) < 0) {
            throw new SolicitudInvalidaException("El precio máximo no puede ser menor que el precio mínimo.");
        }

        PageRequest paginacion = crearPaginacion(page, size);

        Specification<PaqueteTuristico> especificacion = (root, query, cb) -> {
            List<Predicate> condiciones = new ArrayList<>();
            condiciones.add(cb.equal(root.get("estado"), EstadoPaquete.PUBLICADO));
            agregarFiltroBuscar(buscar, root, cb, condiciones);
            if (destinoId != null) {
                condiciones.add(cb.equal(root.get("destino").get("idDestino"), destinoId));
            }
            if (precioMin != null) {
                condiciones.add(cb.greaterThanOrEqualTo(root.get("precio"), precioMin));
            }
            if (precioMax != null) {
                condiciones.add(cb.lessThanOrEqualTo(root.get("precio"), precioMax));
            }
            return cb.and(condiciones.toArray(Predicate[]::new));
        };

        Page<PaqueteTuristico> resultado = paqueteRepository.findAll(especificacion, paginacion);
        return convertirAPaginaResponse(resultado);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PaqueteDetallePublicoResponse obtenerDetallePublicado(Long paqueteId) {
        validarIdPositivo(paqueteId, "El identificador del paquete");
        PaqueteTuristico paquete = paqueteRepository.findByIdAndEstadoConDestino(paqueteId, EstadoPaquete.PUBLICADO)
                .orElseThrow(() -> new RecursoNoEncontradoException("El paquete turístico no existe o no está disponible."));

        LocalDateTime ahora = ahoraLima();
        LocalDate hoyLima = ahora.toLocalDate();

        // Deduplica servicios por servicioId y los ordena por ID para no exponer proveedores al catálogo público.
        Map<Long, ServicioIncluidoResponse> serviciosUnicos = new LinkedHashMap<>();
        for (PaqueteServicio ps : paqueteServicioRepository.findByPaqueteIdConDetalle(paqueteId)) {
            var servicio = ps.getProveedorServicio().getServicio();
            serviciosUnicos.putIfAbsent(
                    servicio.getIdServicio(),
                    new ServicioIncluidoResponse(servicio.getIdServicio(), servicio.getNombre())
            );
        }
        List<ServicioIncluidoResponse> servicios = serviciosUnicos.values().stream()
                .sorted(Comparator.comparing(ServicioIncluidoResponse::id))
                .toList();

        List<ItinerarioDiaResponse> itinerario = itinerarioRepository.findByPaqueteIdOrderByNumeroDiaAsc(paqueteId)
                .stream()
                .map(dia -> new ItinerarioDiaResponse(dia.getNumeroDia(), dia.getDescripcion()))
                .toList();

        // El catálogo público solo muestra salidas DISPONIBLE estrictamente posteriores a hoy en Lima.
        List<SalidaProgramadaResponse> salidas = salidaProgramadaRepository
                .findByPaqueteIdAndEstadoAndFechaSalidaAfterOrderByFechaSalidaAsc(
                        paqueteId, EstadoSalida.DISPONIBLE, hoyLima)
                .stream()
                .map(salida -> mapearSalidaConDisponibilidad(salida, paquete.getDuracionDias(), ahora))
                .toList();

        int duracionDias = paquete.getDuracionDias();
        int duracionNoches = duracionDias - 1;

        return new PaqueteDetallePublicoResponse(
                paquete.getId(),
                paquete.getDestino().getNombre(),
                paquete.getNombre(),
                paquete.getSubtitulo(),
                paquete.getDescripcion(),
                paquete.getPrecio(),
                duracionDias,
                duracionNoches,
                construirUrlImagen(paquete.getId()),
                paquete.getEstado(),
                servicios,
                itinerario,
                salidas
        );
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PaqueteImagenResponse obtenerImagen(Long paqueteId, boolean esAdmin) {
        return obtenerImagen(paqueteId, null, esAdmin);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PaqueteImagenResponse obtenerImagen(Long paqueteId, Long actorId, boolean esAdmin) {
        validarIdPositivo(paqueteId, "El identificador del paquete");
        PaqueteTuristico paquete = paqueteRepository.findById(paqueteId)
                .orElseThrow(() -> new RecursoNoEncontradoException("El paquete turístico no existe."));

        // Permite ver la imagen si el paquete está publicado, si el usuario es ADMIN,
        // o si es un cliente autenticado con alguna reserva previa sobre este paquete.
        boolean autorizado = esAdmin
                || paquete.getEstado() == EstadoPaquete.PUBLICADO
                || (actorId != null && reservaRepository.existsByClienteIdAndSalidaPaqueteId(actorId, paqueteId));
        if (!autorizado) {
            throw new RecursoNoEncontradoException("El paquete turístico no está disponible.");
        }

        return paqueteImagenStorageService.cargar(paquete.getImagenPrincipal());
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<ProveedorServicioDisponibleResponse> listarProveedoresServiciosActivos() {
        return proveedorServicioRepository.findActivasConProveedorYServicio().stream()
                .map(ps -> new ProveedorServicioDisponibleResponse(
                        ps.getId(),
                        ps.getProveedor().getIdProveedor(),
                        ps.getProveedor().getNombre(),
                        ps.getServicio().getIdServicio(),
                        ps.getServicio().getNombre()
                ))
                .toList();
    }

    private Destino obtenerDestinoActivo(Long destinoId) {
        validarIdPositivo(destinoId, "El destino");
        Destino destino = destinoRepository.findById(destinoId)
                .orElseThrow(() -> new RecursoNoEncontradoException("El destino seleccionado no existe."));
        if (!Boolean.TRUE.equals(destino.getEstado())) {
            throw new ConflictoNegocioException("El destino seleccionado no está activo.");
        }
        return destino;
    }

    private List<ProveedorServicio> validarAsociaciones(
            List<PaqueteServicioRequest> serviciosRequest, Set<Long> previas, boolean actualizacion) {
        if (serviciosRequest == null || serviciosRequest.isEmpty()) {
            throw new SolicitudInvalidaException("Debe seleccionar al menos un servicio de proveedor.");
        }

        List<Long> idsSolicitados = new ArrayList<>(serviciosRequest.size());
        Set<Long> idsUnicos = new HashSet<>();
        for (PaqueteServicioRequest item : serviciosRequest) {
            if (item == null || item.proveedorServicioId() == null || item.proveedorServicioId() <= 0) {
                throw new SolicitudInvalidaException("Cada asociación proveedor-servicio debe tener un ID positivo.");
            }
            if (!idsUnicos.add(item.proveedorServicioId())) {
                throw new ConflictoNegocioException("No se permiten asociaciones proveedor-servicio repetidas en el paquete.");
            }
            idsSolicitados.add(item.proveedorServicioId());
        }

        List<ProveedorServicio> encontrados = proveedorServicioRepository.findAllById(idsSolicitados);
        Map<Long, ProveedorServicio> porId = new HashMap<>(encontrados.size());
        for (ProveedorServicio ps : encontrados) {
            porId.put(ps.getId(), ps);
        }

        List<ProveedorServicio> resultado = new ArrayList<>(idsSolicitados.size());
        for (Long id : idsSolicitados) {
            ProveedorServicio asociacion = porId.get(id);
            if (asociacion == null) {
                if (actualizacion) {
                    throw new SolicitudInvalidaException("La asociación proveedor-servicio no existe.");
                }
                throw new RecursoNoEncontradoException("Una o más asociaciones proveedor-servicio no existen.");
            }
            if (!previas.contains(id) && (!asociacion.getProveedor().isEstado()
                    || !Boolean.TRUE.equals(asociacion.getServicio().getEstado()))) {
                throw new ConflictoNegocioException("Todas las asociaciones proveedor-servicio deben estar activas.");
            }
            resultado.add(asociacion);
        }
        return resultado;
    }

    private List<ItinerarioDiaRequest> validarItinerarioCompleto(List<ItinerarioDiaRequest> itinerario, int duracionDias) {
        if (itinerario == null || itinerario.isEmpty()) {
            throw new SolicitudInvalidaException("El itinerario es obligatorio.");
        }
        if (itinerario.size() != duracionDias) {
            throw new SolicitudInvalidaException("El itinerario debe contener exactamente un registro por cada día de duración.");
        }

        Set<Integer> diasVistos = new HashSet<>();
        List<ItinerarioDiaRequest> copia = new ArrayList<>(itinerario.size());
        for (ItinerarioDiaRequest item : itinerario) {
            if (item == null || item.numeroDia() == null) {
                throw new SolicitudInvalidaException("Cada día del itinerario debe indicar su número de día.");
            }
            int dia = item.numeroDia();
            if (dia < 1 || dia > duracionDias) {
                throw new SolicitudInvalidaException("El número de día del itinerario debe estar entre 1 y " + duracionDias + ".");
            }
            if (!diasVistos.add(dia)) {
                throw new SolicitudInvalidaException("No puede haber días repetidos en el itinerario.");
            }
            validarTextoLargoObligatorio(item.descripcion(), "La descripción del día " + dia);
            copia.add(item);
        }

        copia.sort(Comparator.comparing(ItinerarioDiaRequest::numeroDia));
        return copia;
    }

    private List<SalidaProgramadaRequest> validarSalidasIniciales(List<SalidaProgramadaRequest> salidas, LocalDate hoyLima) {
        if (salidas == null || salidas.isEmpty()) {
            throw new SolicitudInvalidaException("Debe registrar al menos una salida programada.");
        }

        LocalDate fechaMinima = hoyLima.plusDays(2);
        Set<LocalDate> fechasVistas = new HashSet<>();
        List<SalidaProgramadaRequest> copia = new ArrayList<>(salidas.size());

        for (SalidaProgramadaRequest item : salidas) {
            if (item == null || item.fechaSalida() == null) {
                throw new SolicitudInvalidaException("Cada salida programada debe tener fecha de salida.");
            }
            if (item.cuposTotales() == null || item.cuposTotales() <= 0) {
                throw new SolicitudInvalidaException("Los cupos totales de cada salida deben ser mayores a cero.");
            }
            if (item.fechaSalida().isBefore(fechaMinima)) {
                throw new SolicitudInvalidaException("Las salidas deben programarse desde " + fechaMinima + " en adelante.");
            }
            if (!fechasVistas.add(item.fechaSalida())) {
                throw new ConflictoNegocioException("No se pueden repetir fechas de salida dentro del mismo paquete.");
            }
            copia.add(item);
        }

        copia.sort(Comparator.comparing(SalidaProgramadaRequest::fechaSalida));
        return copia;
    }

    private PaqueteDetalleResponse construirDetalleAdmin(
            PaqueteTuristico paquete,
            List<PaqueteServicio> servicios,
            List<ItinerarioDia> itinerario,
            List<SalidaProgramada> salidas,
            LocalDateTime ahora, boolean tieneReservas) {

        int duracionDias = paquete.getDuracionDias();
        int duracionNoches = duracionDias - 1;

        List<PaqueteServicioResponse> serviciosDto = servicios.stream()
                .sorted(Comparator.comparing(PaqueteServicio::getId))
                .map(ps -> {
                    ProveedorServicio provServ = ps.getProveedorServicio();
                    return new PaqueteServicioResponse(
                            provServ.getId(),
                            provServ.getServicio().getIdServicio(),
                            provServ.getServicio().getNombre(),
                            provServ.getProveedor().getIdProveedor(),
                            provServ.getProveedor().getNombre()
                    );
                })
                .toList();

        List<ItinerarioDiaResponse> itinerarioDto = itinerario.stream()
                .sorted(Comparator.comparing(ItinerarioDia::getNumeroDia))
                .map(dia -> new ItinerarioDiaResponse(dia.getNumeroDia(), dia.getDescripcion()))
                .toList();

        List<SalidaProgramadaResponse> salidasDto = salidas.stream()
                .sorted(Comparator.comparing(SalidaProgramada::getFechaSalida))
                .map(salida -> mapearSalidaConDisponibilidad(salida, duracionDias, ahora))
                .toList();

        return new PaqueteDetalleResponse(
                paquete.getId(),
                paquete.getDestino().getIdDestino(),
                paquete.getDestino().getNombre(),
                paquete.getNombre(),
                paquete.getSubtitulo(),
                paquete.getDescripcion(),
                paquete.getPrecio(),
                duracionDias,
                duracionNoches,
                construirUrlImagen(paquete.getId()),
                paquete.getEstado(),
                paquete.getFechaCreacion(),
                serviciosDto,
                itinerarioDto,
                salidasDto,
                tieneReservas
        );
    }

    private SalidaProgramadaResponse mapearSalidaConDisponibilidad(
            SalidaProgramada salida, int duracionDias, LocalDateTime ahora) {
        DisponibilidadSalidaResponse disponibilidad = disponibilidadSalidaService.consultar(salida.getId(), ahora);
        LocalDate fechaRetorno = salida.getFechaSalida().plusDays(duracionDias - 1L);
        return new SalidaProgramadaResponse(
                salida.getId(),
                salida.getFechaSalida(),
                fechaRetorno,
                disponibilidad.cuposTotales(),
                disponibilidad.cuposDisponibles(),
                salida.getEstado(),
                disponibilidad.permiteReservar()
        );
    }

    private PaquetesPaginaResponse convertirAPaginaResponse(Page<PaqueteTuristico> pagina) {
        List<PaqueteResumenResponse> contenido = pagina.getContent().stream()
                .map(paquete -> {
                    int duracionDias = paquete.getDuracionDias();
                    return new PaqueteResumenResponse(
                            paquete.getId(),
                            paquete.getNombre(),
                            paquete.getSubtitulo(),
                            paquete.getDestino().getNombre(),
                            paquete.getPrecio(),
                            duracionDias,
                            duracionDias - 1,
                            construirUrlImagen(paquete.getId()),
                            paquete.getEstado()
                    );
                })
                .toList();

        return new PaquetesPaginaResponse(
                contenido,
                pagina.getNumber(),
                pagina.getSize(),
                pagina.getTotalElements(),
                pagina.getTotalPages()
        );
    }

    private void agregarFiltroBuscar(
            String buscar,
            jakarta.persistence.criteria.Root<PaqueteTuristico> root,
            jakarta.persistence.criteria.CriteriaBuilder cb,
            List<Predicate> condiciones) {
        if (buscar != null && !buscar.isBlank()) {
            String texto = buscar.strip().toLowerCase(Locale.ROOT)
                    .replace("!", "!!")
                    .replace("%", "!%")
                    .replace("_", "!_");
            condiciones.add(cb.like(cb.lower(root.get("nombre")), "%" + texto + "%", '!'));
        }
    }

    private PageRequest crearPaginacion(Integer page, Integer size) {
        int pagina = page == null ? 0 : page;
        int tamanio = size == null ? 10 : size;
        if (pagina < 0 || tamanio < 1 || tamanio > 100) {
            throw new SolicitudInvalidaException("La página debe ser >= 0 y el tamaño debe estar entre 1 y 100.");
        }
        return PageRequest.of(pagina, tamanio, ORDEN_LISTADO_PAQUETES);
    }

    private void validarDestinoIdOpcional(Long destinoId) {
        if (destinoId != null && destinoId <= 0) {
            throw new SolicitudInvalidaException("El identificador de destino debe ser positivo.");
        }
    }

    private void validarIdPositivo(Long id, String nombreCampo) {
        if (id == null || id <= 0) {
            throw new SolicitudInvalidaException(nombreCampo + " debe ser positivo.");
        }
    }

    private String validarTextoObligatorio(String valor, int maxCaracteres, String nombreCampo) {
        if (valor == null || valor.isBlank()) {
            throw new SolicitudInvalidaException(nombreCampo + " es obligatorio.");
        }
        String limpio = valor.strip();
        if (limpio.length() > maxCaracteres) {
            throw new SolicitudInvalidaException(nombreCampo + " no puede superar los " + maxCaracteres + " caracteres.");
        }
        return limpio;
    }

    private String normalizarSubtitulo(String subtitulo) {
        if (subtitulo == null || subtitulo.isBlank()) {
            return null;
        }
        String limpio = subtitulo.strip();
        if (limpio.length() > 150) {
            throw new SolicitudInvalidaException("El subtítulo no puede superar los 150 caracteres.");
        }
        return limpio;
    }

    private String validarTextoLargoObligatorio(String valor, String nombreCampo) {
        if (valor == null || valor.isBlank()) {
            throw new SolicitudInvalidaException(nombreCampo + " es obligatoria.");
        }
        String limpio = valor.strip();
        if (limpio.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES_TEXT_MYSQL) {
            throw new SolicitudInvalidaException(nombreCampo + " excede la capacidad máxima permitida.");
        }
        return limpio;
    }

    private void validarPrecio(BigDecimal precio, boolean permiteCero, String nombreCampo) {
        if (precio == null) {
            throw new SolicitudInvalidaException(nombreCampo + " es obligatorio.");
        }
        int comparacion = precio.compareTo(BigDecimal.ZERO);
        if (permiteCero ? comparacion < 0 : comparacion <= 0) {
            throw new SolicitudInvalidaException(nombreCampo + (permiteCero ? " no puede ser negativo." : " debe ser mayor a cero."));
        }
        if (precio.scale() > 2) {
            throw new SolicitudInvalidaException(nombreCampo + " admite como máximo 2 decimales.");
        }
        if (precio.precision() - precio.scale() > MAX_DIGITOS_ENTEROS_PRECIO) {
            throw new SolicitudInvalidaException(nombreCampo + " excede el límite de dígitos permitidos.");
        }
    }

    private LocalDateTime ahoraLima() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
    }

    private String construirUrlImagen(Long paqueteId) {
        return "/api/paquetes/" + paqueteId + "/imagen";
    }
}
