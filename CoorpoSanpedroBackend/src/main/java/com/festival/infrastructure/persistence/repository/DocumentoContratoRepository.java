package com.festival.infrastructure.persistence.repository;

import com.festival.entity.DocumentoContrato;
import com.festival.entity.TipoDocumentoContrato;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DocumentoContratoRepository extends JpaRepository<DocumentoContrato, Long> {
    List<DocumentoContrato> findByContratoIdOrderBySubidoEnAsc(Long contratoId);
    int countByContratoIdAndTipo(Long contratoId, TipoDocumentoContrato tipo);
}
