package com.festival.infrastructure.persistence.repository;

import com.festival.entity.Asignacion;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface AsignacionRepository extends JpaRepository<Asignacion, Long> {

    @EntityGraph(attributePaths = {"planta", "turno"})
    Optional<Asignacion> findByPersonalIdAndFecha(Long personalId, LocalDate fecha);

    @EntityGraph(attributePaths = {"planta", "turno", "personal"})
    List<Asignacion> findByFechaBetween(LocalDate desde, LocalDate hasta);

    @EntityGraph(attributePaths = {"planta", "turno"})
    List<Asignacion> findByPersonalIdAndFechaBetween(Long personalId, LocalDate desde, LocalDate hasta);

    @EntityGraph(attributePaths = {"planta", "turno", "personal"})
    List<Asignacion> findByFechaAndPlantaIdAndQuitadaFalse(LocalDate fecha, Long plantaId);
}
