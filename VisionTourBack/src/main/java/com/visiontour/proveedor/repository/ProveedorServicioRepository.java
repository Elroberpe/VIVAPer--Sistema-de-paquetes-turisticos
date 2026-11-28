package com.visiontour.proveedor.repository;

import com.visiontour.proveedor.entity.ProveedorServicio;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repositorio para consultar asociaciones proveedor-servicio elegibles y proteger referencias en paquetes.
 */
public interface ProveedorServicioRepository extends JpaRepository<ProveedorServicio, Long> {

    // Lista asociaciones elegibles para nuevos paquetes donde tanto el proveedor como el servicio están activos.
    @Query("""
            select ps from ProveedorServicio ps
            join fetch ps.proveedor p
            join fetch ps.servicio s
            where p.estado = true and s.estado = true
            order by s.nombre asc, p.nombre asc, ps.id asc
            """)
    List<ProveedorServicio> findActivasConProveedorYServicio();

    @Query("""
            select ps from ProveedorServicio ps
            join fetch ps.proveedor p
            join fetch ps.servicio s
            where ps.id = :id
            """)
    Optional<ProveedorServicio> findByIdConProveedorYServicio(@Param("id") Long id);

    // Verifica si alguna de las asociaciones proveedor-servicio a retirar ya está usada en paquetes turísticos.
    @Query("""
            select count(paqServ) > 0 from PaqueteServicio paqServ
            where paqServ.proveedorServicio.proveedor.idProveedor = :proveedorId
              and paqServ.proveedorServicio.servicio.idServicio in :servicioIds
            """)
    boolean existenAsociacionesEnPaquetes(@Param("proveedorId") Long proveedorId,
                                          @Param("servicioIds") Collection<Long> servicioIds);
}
