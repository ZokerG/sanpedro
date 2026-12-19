package com.festival.infrastructure.persistence.repository;

import com.festival.entity.Asistencia;
import com.festival.entity.EstadoAsistencia;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface AsistenciaRepository extends JpaRepository<Asistencia, Long> {

    /** Turno abierto (en turno o en descanso) de una persona. */
    Optional<Asistencia> findFirstByPersonalIdAndEstadoNotOrderByHoraEntradaDesc(Long personalId, EstadoAsistencia estado);

    /** La última asistencia del trabajador, abierta o cerrada. */
    Optional<Asistencia> findFirstByPersonalIdOrderByHoraEntradaDesc(Long personalId);

    Optional<Asistencia> findFirstByPersonalIdAndFechaOrderByHoraEntradaDesc(Long personalId, LocalDate fecha);

    List<Asistencia> findByPersonalIdAndFechaBetweenOrderByFechaDescHoraEntradaDesc(Long personalId, LocalDate desde, LocalDate hasta);

    List<Asistencia> findByFechaOrderByHoraEntradaAsc(LocalDate fecha);

    List<Asistencia> findByFechaAndPlantaIdOrderByHoraEntradaAsc(LocalDate fecha, Long plantaId);

    List<Asistencia> findByFechaBetween(LocalDate desde, LocalDate hasta);

    List<Asistencia> findByFechaBetweenAndPlantaId(LocalDate desde, LocalDate hasta, Long plantaId);

    List<Asistencia> findByEstadoNot(EstadoAsistencia estado);

    /** Fecha de la primera jornada cerrada de la persona (cuándo empezó a trabajar). Null si nunca ha trabajado. */
    @Query("select min(a.fecha) from Asistencia a where a.personal.id = :personalId and a.horaSalida is not null")
    LocalDate primeraJornada(@Param("personalId") Long personalId);
}
