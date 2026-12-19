package com.festival.infrastructure.persistence.repository;

import com.festival.entity.Compra;
import com.festival.entity.EstadoCompra;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface CompraRepository extends JpaRepository<Compra, Long> {

    @Query("""
            select c from Compra c join fetch c.proveedor join fetch c.categoria left join fetch c.planta
            join fetch c.registradaPor
            where c.fechaCompra between :desde and :hasta
            order by c.fechaCompra desc, c.id desc
            """)
    List<Compra> buscarEnRango(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta);

    @Query("""
            select c from Compra c join fetch c.proveedor join fetch c.categoria left join fetch c.planta
            join fetch c.registradaPor
            where c.estado = :estado
            order by c.fechaCompra asc, c.id asc
            """)
    List<Compra> buscarPorEstado(@Param("estado") EstadoCompra estado);

    long countByEstado(EstadoCompra estado);
}
