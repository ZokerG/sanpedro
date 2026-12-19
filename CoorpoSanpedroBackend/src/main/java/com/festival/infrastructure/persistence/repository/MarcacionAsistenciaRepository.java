package com.festival.infrastructure.persistence.repository;

import com.festival.entity.EstadoUbicacion;
import com.festival.entity.EstadoVerificacion;
import com.festival.entity.MarcacionAsistencia;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface MarcacionAsistenciaRepository extends JpaRepository<MarcacionAsistencia, Long> {
    Optional<MarcacionAsistencia> findByClaveIdempotencia(String claveIdempotencia);

    List<MarcacionAsistencia> findByAsistenciaIdIn(Collection<Long> asistenciaIds);

    /** Ids de las próximas marcaciones por verificar, las más antiguas primero. */
    @Query("select m.id from MarcacionAsistencia m where m.estadoVerificacion = :estado order by m.id asc")
    List<Long> idsPorEstado(@Param("estado") EstadoVerificacion estado, Pageable pageable);

    long countByEstadoVerificacion(EstadoVerificacion estado);

    long countByEstadoUbicacionAndRevisadoEnIsNull(EstadoUbicacion estado);

    /** Marcaciones con la ubicación sin verificar que nadie ha revisado, las más recientes primero. */
    @Query("""
            select m from MarcacionAsistencia m
            join fetch m.asistencia a
            join fetch a.personal p
            join fetch a.planta pl
            where m.estadoUbicacion = com.festival.entity.EstadoUbicacion.NO_VERIFICADA
              and m.revisadoEn is null
              and (:plantaId is null or pl.id = :plantaId)
            order by m.fechaHora desc
            """)
    List<MarcacionAsistencia> buscarUbicacionNoVerificada(@Param("plantaId") Long plantaId, Pageable pageable);

    @Query("""
            select m from MarcacionAsistencia m
            join fetch m.asistencia a
            join fetch a.personal p
            join fetch a.planta pl
            where m.estadoVerificacion = :estado
              and (:plantaId is null or pl.id = :plantaId)
            order by m.fechaHora desc
            """)
    List<MarcacionAsistencia> buscarPorEstado(@Param("estado") EstadoVerificacion estado,
                                              @Param("plantaId") Long plantaId,
                                              Pageable pageable);

    /**
     * Marcaciones con foto anteriores al límite que no están pendientes de revisión:
     * ya revisadas, o sin novedad facial ni de ubicación.
     */
    @Query("""
            select m from MarcacionAsistencia m join fetch m.asistencia
            where m.fotoRuta is not null and m.fechaHora < :limite
              and (m.revisadoEn is not null
                   or ((m.estadoVerificacion is null or m.estadoVerificacion not in :pendientes)
                       and (m.estadoUbicacion is null or m.estadoUbicacion <> :ubicacionPendiente)))
            order by m.id asc
            """)
    List<MarcacionAsistencia> fotosVencidas(@Param("limite") java.time.LocalDateTime limite,
                                            @Param("pendientes") Collection<com.festival.entity.EstadoVerificacion> pendientes,
                                            @Param("ubicacionPendiente") com.festival.entity.EstadoUbicacion ubicacionPendiente,
                                            Pageable pageable);
}
