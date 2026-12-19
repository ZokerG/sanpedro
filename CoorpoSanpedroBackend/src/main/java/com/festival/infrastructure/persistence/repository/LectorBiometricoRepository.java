package com.festival.infrastructure.persistence.repository;

import com.festival.entity.LectorBiometrico;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LectorBiometricoRepository extends JpaRepository<LectorBiometrico, Long> {

    @EntityGraph(attributePaths = "planta")
    Optional<LectorBiometrico> findByHost(String host);

    @EntityGraph(attributePaths = "planta")
    List<LectorBiometrico> findAllByOrderByNombreAsc();

    boolean existsByHostAndIdNot(String host, Long id);

    boolean existsByHost(String host);
}
