package com.festival.infrastructure.persistence.repository;

import com.festival.entity.Proveedor;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProveedorRepository extends JpaRepository<Proveedor, Long> {
    List<Proveedor> findAllByOrderByNombreAsc();
    boolean existsByNitIgnoreCase(String nit);
    boolean existsByNitIgnoreCaseAndIdNot(String nit, Long id);
}
