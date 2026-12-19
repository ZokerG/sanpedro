package com.festival.infrastructure.persistence.repository;

import com.festival.entity.Cliente;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ClienteRepository extends JpaRepository<Cliente, Long> {
    boolean existsByNombreIgnoreCase(String nombre);
    boolean existsByNit(String nit);
    List<Cliente> findAllByOrderByNombreAsc();
}
