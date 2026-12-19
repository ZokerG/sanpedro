package com.festival.infrastructure.persistence.repository;

import com.festival.entity.Area;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AreaRepository extends JpaRepository<Area, Long> {
    List<Area> findByPlantaIdOrderByNombreAsc(Long plantaId);
    boolean existsByPlantaIdAndNombreIgnoreCase(Long plantaId, String nombre);
}
