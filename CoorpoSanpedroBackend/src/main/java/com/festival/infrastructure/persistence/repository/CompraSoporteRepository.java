package com.festival.infrastructure.persistence.repository;

import com.festival.entity.CompraSoporte;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CompraSoporteRepository extends JpaRepository<CompraSoporte, Long> {
    List<CompraSoporte> findByCompraIdOrderByIdAsc(Long compraId);
}
