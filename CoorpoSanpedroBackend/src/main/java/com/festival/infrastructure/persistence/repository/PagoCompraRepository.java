package com.festival.infrastructure.persistence.repository;

import com.festival.entity.PagoCompra;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PagoCompraRepository extends JpaRepository<PagoCompra, Long> {
    List<PagoCompra> findByCompraIdOrderByFechaAscIdAsc(Long compraId);
    List<PagoCompra> findByEliminadoFalse();
}
