package com.festival.infrastructure.persistence.repository;

import com.festival.entity.Turno;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TurnoRepository extends JpaRepository<Turno, Long> {
    List<Turno> findByPlantaIdOrderByHoraInicioAsc(Long plantaId);
    boolean existsByPlantaIdAndNombreIgnoreCase(Long plantaId, String nombre);
}
