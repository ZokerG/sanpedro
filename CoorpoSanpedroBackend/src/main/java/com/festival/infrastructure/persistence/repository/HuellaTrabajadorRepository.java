package com.festival.infrastructure.persistence.repository;

import com.festival.entity.HuellaTrabajador;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HuellaTrabajadorRepository extends JpaRepository<HuellaTrabajador, Long> {

    List<HuellaTrabajador> findByPersonalIdAndLectorId(Long personalId, Long lectorId);
}
