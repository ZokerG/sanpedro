package com.festival.infrastructure.persistence.repository;

import com.festival.entity.MarcacionLector;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface MarcacionLectorRepository extends JpaRepository<MarcacionLector, Long> {

    Optional<MarcacionLector> findByHostAndSerialEvento(String host, Long serialEvento);

    @EntityGraph(attributePaths = {"lector", "personal"})
    List<MarcacionLector> findByFechaHoraBetweenOrderByFechaHoraDesc(LocalDateTime desde, LocalDateTime hasta);
}
