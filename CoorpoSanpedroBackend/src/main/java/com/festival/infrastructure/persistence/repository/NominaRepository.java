package com.festival.infrastructure.persistence.repository;

import com.festival.entity.Nomina;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NominaRepository extends JpaRepository<Nomina, Long> {
}
