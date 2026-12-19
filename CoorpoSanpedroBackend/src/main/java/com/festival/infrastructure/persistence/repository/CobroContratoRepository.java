package com.festival.infrastructure.persistence.repository;

import com.festival.entity.CobroContrato;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CobroContratoRepository extends JpaRepository<CobroContrato, Long> {
    List<CobroContrato> findByEliminadoFalse();
    List<CobroContrato> findByContratoIdOrderByFechaDescIdDesc(Long contratoId);
}
