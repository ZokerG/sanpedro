package com.festival.infrastructure.persistence.repository;

import com.festival.entity.Personal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PersonalRepository extends JpaRepository<Personal, Long> {
    List<Personal> findByTipoPersonal_Id(Long tipoPersonalId);
    List<Personal> findByActivoTrue();
    Optional<Personal> findByNumeroDocumento(String numeroDocumento);
    boolean existsByNumeroDocumento(String numeroDocumento);

    long countByCargo_Id(Long cargoId);
    long countByTipoPersonal_Id(Long tipoPersonalId);
    Optional<Personal> findByEmail(String email);
    Optional<Personal> findByCodigoQr(String codigoQr);
    Optional<Personal> findByUsuarioId(Long usuarioId);
    List<Personal> findByPlantaId(Long plantaId);
}
