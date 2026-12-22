package com.festival.infrastructure.persistence.repository;

import com.festival.entity.TipoPersonal;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TipoPersonalRepository extends JpaRepository<TipoPersonal, Long> {
    Optional<TipoPersonal> findByNombreIgnoreCase(String nombre);
}
