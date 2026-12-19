package com.festival.infrastructure.persistence.repository;

import com.festival.entity.Ausencia;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface AusenciaRepository extends JpaRepository<Ausencia, Long> {

    Optional<Ausencia> findByPersonalIdAndFecha(Long personalId, LocalDate fecha);

    boolean existsByPersonalIdAndFecha(Long personalId, LocalDate fecha);

    List<Ausencia> findByFechaAndPersonalIdIn(LocalDate fecha, Collection<Long> personalIds);

    @Query("""
            select a from Ausencia a join fetch a.personal p join fetch a.planta pl
            where a.fecha between :desde and :hasta and (:plantaId is null or pl.id = :plantaId)
            order by a.fecha, p.primerNombre
            """)
    List<Ausencia> buscarEnRango(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta,
                                 @Param("plantaId") Long plantaId);
}
