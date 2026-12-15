package com.visiontour.reserva.repository;

import com.visiontour.reserva.entity.Reserva;
import com.visiontour.reserva.enums.EstadoReserva;
import com.visiontour.devolucion.enums.EstadoDevolucion;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;


/**
 * Repositorio principal de reservas, incluyendo cálculo único de ocupación y bloqueo ordenado.
 */
public interface ReservaRepository extends JpaRepository<Reserva, Long> {

    boolean existsBySalidaPaqueteId(Long paqueteId);

    // Fuente única de cupos ocupados (no espera a que el scheduler persista VENCIDA).
    @Query("""
            select coalesce(sum(r.cantidadPersonas), 0)
            from Reserva r
            where r.salida.id = :salidaId
              and (
                  r.estado in (com.visiontour.reserva.enums.EstadoReserva.PENDIENTE,
                               com.visiontour.reserva.enums.EstadoReserva.CONFIRMADA)
                  or (r.estado = com.visiontour.reserva.enums.EstadoReserva.OBSERVADA
                      and (r.requiereRevisionManual = true
                           or r.fechaVencimientoCorreccion >= :limiteSalida
                           or r.fechaVencimientoCorreccion > :ahora
                           or r.fechaVencimientoCorreccion is null))
              )
            """)
    long sumarCuposOcupados(@Param("salidaId") Long salidaId,
                            @Param("limiteSalida") LocalDateTime limiteSalida,
                            @Param("ahora") LocalDateTime ahora);

    // Lectura escalar sin bloqueo para adquirir lock de Salida antes que Reserva.
    @Query("select r.salida.id from Reserva r where r.id = :reservaId")
    Optional<Long> findSalidaIdByReservaId(@Param("reservaId") Long reservaId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Reserva r where r.id = :id")
    Optional<Reserva> findByIdForUpdate(@Param("id") Long id);

    // Carga salida, paquete y destino en la misma consulta para evitar N+1 al listar reservas.
    @EntityGraph(attributePaths = {"salida", "salida.paquete", "salida.paquete.destino"})
    Page<Reserva> findByClienteIdOrderByFechaReservaDescIdDesc(Long clienteId, Pageable pageable);

    @EntityGraph(attributePaths = {"salida", "salida.paquete", "salida.paquete.destino"})
    Page<Reserva> findAllByOrderByFechaReservaDescIdDesc(Pageable pageable);

    @EntityGraph(attributePaths = {"salida", "salida.paquete", "salida.paquete.destino"})
    Page<Reserva> findByEstadoOrderByFechaReservaDescIdDesc(EstadoReserva estado, Pageable pageable);

    @EntityGraph(attributePaths = {
            "salida", "salida.paquete", "salida.paquete.destino"
    })
    @Query("""
        select r from Reserva r
        where (:estado is null or r.estado = :estado)
          and (:estadoDevolucion is null or exists (
              select 1 from PagoDevolucion d
              where d.pago.reserva.id = r.id
                and d.estado = :estadoDevolucion
          ))
        order by r.fechaReserva desc, r.id desc
        """)
    Page<Reserva> findAdministracionFiltrado(
            @Param("estado") EstadoReserva estado,
            @Param("estadoDevolucion") EstadoDevolucion estadoDevolucion,
            Pageable pageable
    );

    // Permite validar si un cliente reservó este paquete (autorización de imagen aunque pase a INACTIVO).
    boolean existsByClienteIdAndSalidaPaqueteId(Long clienteId, Long paqueteId);

    // Selecciona IDs candidatos para procesar vencimientos o retenciones al llegar la fecha de salida.
    @Query("""
            select r.id from Reserva r
            join r.salida s
            where r.estado in (com.visiontour.reserva.enums.EstadoReserva.PENDIENTE,
                               com.visiontour.reserva.enums.EstadoReserva.OBSERVADA)
              and (
                  r.fechaVencimientoCorreccion <= :ahora
                  or s.fechaSalida <= :hoy
              )
            """)
    List<Long> findIdsCandidatasProcesamiento(@Param("ahora") LocalDateTime ahora,
                                              @Param("hoy") java.time.LocalDate hoy,
                                              Pageable pageable);
}
