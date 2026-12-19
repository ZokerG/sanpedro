package com.festival.infrastructure.persistence.repository;

import com.festival.entity.EventoContrato;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EventoContratoRepository extends JpaRepository<EventoContrato, Long> {
    List<EventoContrato> findByContratoIdOrderByFechaDesc(Long contratoId);
}
