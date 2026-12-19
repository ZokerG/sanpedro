package com.festival.infrastructure.persistence.repository;

import com.festival.entity.AlertaCorreo;
import com.festival.entity.EstadoAlertaCorreo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AlertaCorreoRepository extends JpaRepository<AlertaCorreo, Long> {
    boolean existsByGmailId(String gmailId);
    List<AlertaCorreo> findByEstadoOrderByFechaDesc(EstadoAlertaCorreo estado);
    List<AlertaCorreo> findAllByOrderByFechaDesc();
    long countByEstado(EstadoAlertaCorreo estado);
}
