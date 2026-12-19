package com.festival.infrastructure.persistence.repository;

import com.festival.entity.AutorizacionBiometrica;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface AutorizacionBiometricaRepository extends JpaRepository<AutorizacionBiometrica, Long> {
    /** La más reciente define el estado actual del trabajador. */
    Optional<AutorizacionBiometrica> findFirstByPersonalIdOrderByFechaDesc(Long personalId);
    List<AutorizacionBiometrica> findByPersonalIdInOrderByFechaDesc(Collection<Long> personalIds);
}
