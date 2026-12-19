package com.festival.infrastructure.persistence.repository;

import com.festival.entity.EventoCompra;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EventoCompraRepository extends JpaRepository<EventoCompra, Long> {
    List<EventoCompra> findByCompraIdOrderByFechaAscIdAsc(Long compraId);
}
