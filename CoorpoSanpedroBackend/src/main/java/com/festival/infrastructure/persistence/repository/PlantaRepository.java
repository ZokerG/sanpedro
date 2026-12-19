package com.festival.infrastructure.persistence.repository;

import com.festival.entity.Planta;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

@Repository
public interface PlantaRepository extends JpaRepository<Planta, Long> {
    boolean existsByNombreIgnoreCase(String nombre);
    List<Planta> findAllByOrderByNombreAsc();
    List<Planta> findByActivaTrueOrderByNombreAsc();

    /** Planta asignada a la encargada (activa o no). */
    @Query("select p from Usuario u join u.plantas p where u.id = :usuarioId and p.id = :plantaId")
    Optional<Planta> findAsignada(@Param("usuarioId") Long usuarioId, @Param("plantaId") Long plantaId);

    /** Plantas activas asignadas a la encargada, por nombre. */
    @Query("select p from Usuario u join u.plantas p where u.id = :usuarioId and p.activa = true order by p.nombre")
    List<Planta> findAsignadasActivas(@Param("usuarioId") Long usuarioId);
}
