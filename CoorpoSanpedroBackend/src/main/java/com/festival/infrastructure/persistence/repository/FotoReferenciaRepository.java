package com.festival.infrastructure.persistence.repository;

import com.festival.entity.FotoReferencia;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface FotoReferenciaRepository extends JpaRepository<FotoReferencia, Long> {
    List<FotoReferencia> findByPersonalIdOrderByFechaAsc(Long personalId);
    List<FotoReferencia> findByPersonalIdIn(Collection<Long> personalIds);
}
