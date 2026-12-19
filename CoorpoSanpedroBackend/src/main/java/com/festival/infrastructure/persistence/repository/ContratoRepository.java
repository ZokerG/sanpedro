package com.festival.infrastructure.persistence.repository;

import com.festival.entity.Contrato;
import com.festival.entity.EtapaContrato;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ContratoRepository extends JpaRepository<Contrato, Long> {
    List<Contrato> findAllByOrderByCreatedAtDesc();
    List<Contrato> findByClienteIdOrderByCreatedAtDesc(Long clienteId);
    long countByEtapa(EtapaContrato etapa);
    boolean existsByNumeroOrdenCompraIgnoreCase(String numeroOrdenCompra);
    Optional<Contrato> findFirstByClienteIdAndReferenciaClienteIgnoreCase(Long clienteId, String referenciaCliente);
}
