package com.festival.infrastructure.persistence.repository;

import com.festival.entity.EstadoNomina;
import com.festival.entity.LiquidacionNomina;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface LiquidacionNominaRepository extends JpaRepository<LiquidacionNomina, Long> {

    /** Liquidaciones de nóminas pagadas con fecha de pago en el rango, con nómina, persona y plantas ya cargadas. */
    @Query("select l from LiquidacionNomina l join fetch l.nomina n join fetch l.personal p "
            + "left join fetch n.planta left join fetch p.planta "
            + "where n.estado = :estado and n.fechaPago between :desde and :hasta")
    List<LiquidacionNomina> pagadasEntre(@Param("estado") EstadoNomina estado, @Param("desde") LocalDate desde,
                                         @Param("hasta") LocalDate hasta);
}
