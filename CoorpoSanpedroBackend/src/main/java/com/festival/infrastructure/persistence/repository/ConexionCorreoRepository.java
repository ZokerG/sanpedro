package com.festival.infrastructure.persistence.repository;

import com.festival.entity.ConexionCorreo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ConexionCorreoRepository extends JpaRepository<ConexionCorreo, Long> {
}
