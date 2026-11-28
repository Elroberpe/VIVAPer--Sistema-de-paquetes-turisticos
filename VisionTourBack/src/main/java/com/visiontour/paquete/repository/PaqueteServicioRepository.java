package com.visiontour.paquete.repository;

import com.visiontour.paquete.entity.PaqueteServicio;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repositorio para consultar los servicios de proveedores incluidos en un paquete.
 */
public interface PaqueteServicioRepository extends JpaRepository<PaqueteServicio, Long> {

    @Query("""
            select ps from PaqueteServicio ps
            join fetch ps.proveedorServicio provServ
            join fetch provServ.proveedor
            join fetch provServ.servicio
            where ps.paquete.id = :paqueteId
            order by ps.id asc
            """)
    List<PaqueteServicio> findByPaqueteIdConDetalle(@Param("paqueteId") Long paqueteId);
}
